package com.makefunstuff.herdr.core

import com.makefunstuff.herdr.core.push.Alert
import com.makefunstuff.herdr.core.push.AlertChange
import com.makefunstuff.herdr.core.push.Alerts
import com.makefunstuff.herdr.core.push.HerdrPush
import com.makefunstuff.herdr.core.push.PushEvent
import com.makefunstuff.herdr.core.push.PushMessages
import com.makefunstuff.herdr.core.push.PushSeal
import com.makefunstuff.herdr.core.push.QuietHours
import com.makefunstuff.herdr.core.ssh.CommandResult
import com.makefunstuff.herdr.core.usage.HerdrUsage
import com.makefunstuff.herdr.core.usage.ProviderKind
import com.makefunstuff.herdr.core.usage.UsageLimit
import com.makefunstuff.herdr.core.usage.UsageReader
import com.makefunstuff.herdr.core.usage.UsageReport
import com.makefunstuff.herdr.core.usage.UsageRules
import com.makefunstuff.herdr.core.usage.UsageWords
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A machine's AI providers: what herdr-usage reads there, how the app words it, and herdr-push's warnings. */
class UsageTest {
    private val usageScript = File(System.getProperty("herdrUsage") ?: "../host/herdr-usage/herdr-usage")
    private val utc = ZoneOffset.UTC

    /** 2026-10-17 07:42 UTC. */
    private val now = 1792222920L

    private fun python(): Boolean = runCatching {
        ProcessBuilder("python3", "--version").redirectErrorStream(true).start().waitFor(10, TimeUnit.SECONDS)
    }.getOrDefault(false)

    /** As the script prints it: one line, after whatever a login shell printed first. */
    private val sample = "motd noise\n" + """
        {"ok": true, "v": 1, "version": "1", "at": $now, "today": "2026-10-17", "partial": true, "providers": [
          {"id": "claude", "name": "Claude Code", "kind": "subscription", "plan": "Max 5x", "readAt": $now,
           "limits": [{"id": "session", "name": "5-hour session", "percent": 82.0, "resets": ${now + 3 * 3600 + 18 * 60}, "window": 18000},
                      {"id": "weekly", "name": "Weekly", "percent": 47.0, "resets": ${now + 3 * 86400}, "window": 604800}],
           "days": [{"day": "2026-10-17", "tokens": 2100000, "cost": 0}],
           "tasks": [{"id": "herdr-android/9", "title": "Show when", "tokens": 4200000, "cost": 0}, {"id": "@coordinator", "title": "The Coordinator", "tokens": 5, "cost": 0}],
           "agents": [{"name": "claude · claude-opus-5-5", "tokens": 9600000, "cost": 0}],
           "match": ["claude", "pi/anthropic"]},
          {"id": "deepseek", "name": "DeepSeek", "kind": "api", "key": "pi",
           "spend": {"currency": "USD", "balance": 7.63, "today": 0.31, "month": 4.12, "estimated": true}, "match": ["pi/deepseek"]},
          {"id": "opencode-go", "name": "OpenCode Go", "kind": "api", "match": ["pi/opencode-go"],
           "limits": [{"id": "week", "name": "Weekly (est.)", "percent": 97.0, "window": 604800, "estimated": true}]},
          {"id": "local:llama.cpp", "name": "llama.cpp", "kind": "local", "running": true, "models": ["qwen3.8-27b"], "match": ["pi/llama.cpp"]}
        ]}
    """.trimIndent().lines().joinToString(" ")

    @Test
    fun bundledScriptIsTheOneInHost() {
        assertEquals(usageScript.readText(), HerdrUsage.script)
        // The app copies its own over a machine's copy that says another version: the two must agree.
        assertTrue(HerdrUsage.script.lineSequence().take(3).any { it == "# version: ${HerdrUsage.VERSION}" })
        assertTrue("VERSION = \"${HerdrUsage.VERSION}\"" in HerdrUsage.script)
    }

    @Test
    fun readsTheReport() {
        val r = UsageReader.parse(sample)
        assertEquals(now, r.at)
        assertTrue(r.partial)
        assertEquals(listOf("claude", "deepseek", "opencode-go", "local:llama.cpp"), r.providers.map { it.id })
        val claude = r.providers[0]
        assertEquals(ProviderKind.Subscription, claude.kind)
        assertEquals("Max 5x", claude.plan)
        assertEquals(82.0, claude.tightest?.percent)
        assertEquals(18000L, claude.limits[0].window)
        assertTrue(claude.tasks[1].coordinator)
        assertEquals("Claude", claude.short)
        assertEquals(7.63, r.providers[1].spend?.balance)
        assertTrue(r.providers[1].spend!!.estimated)
        assertEquals(ProviderKind.Local, r.providers[3].kind)
        assertEquals(true, r.providers[3].running)
        // Kept as the app's cache, it reads back the same.
        assertEquals(r.providers, UsageReader.cached(r.raw)?.providers)
        // A refusal says why.
        val e = runCatching { UsageReader.parse("""{"ok": false, "msg": "no python"}""") }.exceptionOrNull()
        assertEquals("no python", e?.message)
    }

    @Test
    fun levelsAndTheGlance() {
        assertEquals(listOf(0, 80, 80, 95, 100, 100), listOf(79.9, 80.0, 94.0, 95.0, 100.0, 130.0).map(UsageRules::level))
        val r = UsageReader.parse(sample)
        // The provider's own count before an estimate, though the estimate is higher.
        val t = assertNotNull(UsageRules.tightest(mapOf("devbox" to r), now))
        assertEquals("devbox", t.machineId)
        assertEquals("Claude 82% · resets 11:00", UsageRules.glance(t, now, utc))
        assertEquals(80, t.level)
        // Only estimates: they count.
        val est = UsageReport(now, providers = listOf(r.providers[2]))
        assertEquals("OpenCode Go 97%", UsageRules.glance(UsageRules.tightest(mapOf("m" to est), now)!!, now, utc))
        assertNull(UsageRules.tightest(mapOf("m" to UsageReport(now)), now))
        // Reset times as the phone's clock says them.
        assertEquals("11:00", UsageWords.at(now + 3 * 3600 + 18 * 60, now, utc))
        assertEquals("Tue 07:42", UsageWords.at(now + 3 * 86400, now, utc))
        assertEquals("Oct 27", UsageWords.at(now + 10 * 86400, now, utc))
        assertEquals("$7.63", UsageWords.money(7.63, "USD"))
        assertEquals("$1,234", UsageWords.money(1234.4, "USD"))
        assertEquals("12 credits", UsageWords.money(12.0, "credits"))
        assertEquals(listOf("812", "12.5k", "123k", "3.4M", "120M"), listOf(812L, 12_500L, 123_456L, 3_400_000L, 120_000_000L).map(UsageWords::tokens))
    }

    @Test
    fun whatAnAgentHasLeft() {
        val r = UsageReader.parse(sample)
        fun left(agent: String) = UsageRules.leftFor(agent, r, now, utc)
        assertEquals("18% left · resets 11:00", left("claude/claude-opus-5-5")?.words)
        assertEquals(80, left("claude")?.level)
        // pi on Claude's subscription (an OAuth login there) counts on Claude's card.
        assertEquals("claude", left("pi/anthropic/claude-opus-5-5")?.provider?.id)
        assertEquals("$7.63 left", left("pi/deepseek/deepseek-flash")?.words)
        assertEquals("local, no limit", left("pi/llama.cpp/qwen3.8-27b")?.words)
        assertEquals("3% left (est.)", left("pi/opencode-go/deepseek-v4.1-flash")?.words)
        assertEquals(95, left("pi/opencode-go/x")?.level)
        // Not a prefix of a longer name, and nothing for what isn't known.
        assertNull(left("claudette"))
        assertNull(left("codex/gpt-6.1-sol"))
        assertNull(UsageRules.leftFor("claude", null, now, utc))
        val out = r.providers[0].copy(limits = listOf(UsageLimit("session", "5-hour session", 100.0, now + 3600)))
        assertEquals("out until 08:42", UsageRules.left(out, now, utc))
        assertEquals(100, UsageRules.pressure(r.providers[1].copy(spend = r.providers[1].spend!!.copy(balance = 0.0)), now))
    }

    @Test
    fun aLimitStartsAgainOnceItsResetTimeHasPassed() {
        val r = UsageReader.parse(sample)
        val reset = now + 3 * 3600 + 18 * 60
        // Claude's session at 98%, read before 11:00.
        val read = r.copy(providers = r.providers.map { p -> if (p.id != "claude") p else p.copy(limits = p.limits.map { if (it.id == "session") it.copy(percent = 98.0) else it }) })
        assertEquals("Claude 98% · resets 11:00", UsageRules.glance(UsageRules.tightest(mapOf("m" to read), now)!!, now, utc))
        assertEquals("2% left · resets 11:00", UsageRules.leftFor("claude", read, now, utc)?.words)
        assertEquals(95, UsageRules.leftFor("claude", read, now, utc)?.level)
        // Two hours after 11:00, with no newer reading: the session is fresh, the weekly limit is the tightest.
        val later = reset + 2 * 3600
        val t = assertNotNull(UsageRules.tightest(mapOf("m" to read), later))
        assertEquals("weekly", t.limit.id)
        assertEquals("Claude 47% · resets Tue 07:42", UsageRules.glance(t, later, utc))
        assertEquals(0, t.level)
        assertEquals("53% left · resets Tue 07:42", UsageRules.leftFor("claude", read, later, utc)?.words)
        assertEquals(0, UsageRules.leftFor("claude", read, later, utc)?.level)
        val session = read.providers[0].at(later).limits.first { it.id == "session" }
        assertEquals(0.0, session.percent)
        assertNull(session.resets)
        assertEquals(reset, session.wasReset)
        // Exactly at the reset time it is over; a second before, not yet.
        assertEquals(0.0, read.providers[0].limits[0].at(reset).percent)
        assertEquals(98.0, read.providers[0].limits[0].at(reset - 1).percent)
        // A rolling window (no reset time) stays as read.
        assertEquals(97.0, r.providers[2].at(later).limits[0].percent)
    }

    @Test
    fun aProviderThatFailedIsNotOffered() {
        val r = UsageReader.parse(sample)
        val expired = r.copy(providers = r.providers.map { p ->
            if (p.id == "opencode-go") p.copy(error = "The OpenCode Go key has expired: make a new one in the OpenCode console", limits = p.limits.map { it.copy(percent = 1.0) }) else p
        })
        val left = assertNotNull(UsageRules.leftFor("pi/opencode-go/deepseek-v4.1-flash", expired, now, utc))
        assertEquals("The OpenCode Go key has expired", left.words)
        assertEquals(100, left.level)
        // Nor does its estimate count in the glance.
        val only = UsageReport(now, providers = expired.providers.filter { it.id == "opencode-go" })
        assertNull(UsageRules.tightest(mapOf("m" to only), now))
        // A login that expired with nothing else known says so too.
        val claude = r.providers[0].copy(limits = emptyList(), error = "Claude Code's login has expired; it renews the next time Claude Code runs")
        assertEquals("Claude Code's login has expired", UsageRules.left(claude, now, utc))
        assertEquals(100, UsageRules.pressure(claude, now))
    }

    @Test
    fun newerLimitsJoinTheReadingTheAppKeeps() {
        val r = UsageReader.parse(sample)
        // The app's own look while closed reads the limits alone: they replace the old ones, the week of use stays.
        val limits = UsageReader.parse(
            """{"ok": true, "version": "1", "at": ${now + 600}, "providers": [
              {"id": "claude", "name": "Claude Code", "kind": "subscription", "plan": "Max 5x", "readAt": ${now + 600},
               "limits": [{"id": "session", "name": "5-hour session", "percent": 12.0, "resets": ${now + 7 * 3600}, "window": 18000}]},
              {"id": "codex", "name": "Codex", "kind": "subscription", "limits": [{"id": "weekly", "name": "Weekly", "percent": 61.0}]}]}""".lines().joinToString(" "),
        )
        val merged = r.withLimits(limits)
        val claude = merged.providers.first { it.id == "claude" }
        assertEquals(listOf(12.0), claude.limits.map { it.percent })
        assertEquals(now + 600, claude.readAt)
        assertEquals(r.providers[0].days, claude.days)
        assertEquals(r.providers[0].tasks, claude.tasks)
        assertEquals(listOf("claude", "deepseek", "opencode-go", "local:llama.cpp", "codex"), merged.providers.map { it.id })
        // Kept by the app as it was merged, it reads back the same.
        assertEquals(merged.providers, UsageReader.cached(merged.raw)?.providers)
        assertEquals(r.providers, UsageReader.cached(UsageReader.write(r))?.providers)
        // A push's warning carries one limit.
        val pushed = r.withLimit("claude", UsageLimit("session", "5-hour session", 96.0, now + 3600, 18000), now + 60)
        assertEquals(96.0, pushed.providers[0].limits.first { it.id == "session" }.percent)
        assertEquals(47.0, pushed.providers[0].limits.first { it.id == "weekly" }.percent)
        assertEquals(pushed.providers, UsageReader.cached(pushed.raw)?.providers)
        assertEquals(r, r.withLimit("nobody", UsageLimit("x", "x", 1.0), now))
    }

    @Test
    fun warnings() {
        val msg = PushMessages.parse(
            """{"v":1,"host":"devbox","at":5,"events":[
              {"type":"usage","provider":"claude","name":"Claude Code","level":95,
               "limit":{"id":"session","name":"5-hour session","percent":96.0,"resets":${now + 3 * 3600 + 18 * 60},"window":18000}},
              {"type":"usage","provider":"claude","name":"Claude Code","level":0,"limit":{"id":"session","name":"5-hour session","percent":3.0}}]}""",
        )
        val (warn, back) = assertNotNull(msg).events
        val w = assertIs<PushEvent.Usage>(warn)
        assertEquals(95, w.level)
        val alert = assertIs<AlertChange.Show>(Alerts.usage("m1", "devbox", w, now)).alert
        assertEquals(Alerts.usageTag("m1", "claude", "session"), alert.tag)
        assertEquals("Claude Code is almost out: 96% of its 5-hour session limit", alert.title)
        assertTrue(alert.text.startsWith("Resets ") && alert.text.endsWith(" · devbox"), alert.text)
        assertTrue(alert.usage)
        // It can wait: quiet hours hold it.
        assertTrue(QuietHours.holds(alert))
        assertEquals(AlertChange.Clear(alert.tag), Alerts.of("m1", "devbox", back))
        val out = Alerts.usage("m1", "devbox", w.copy(level = 100, limit = w.limit.copy(percent = 100.0)), now) as AlertChange.Show
        assertTrue(out.alert.title.startsWith("Claude Code is out of its 5-hour session allowance until "), out.alert.title)
        assertFalse(out.alert.sig == alert.sig)
        val near = Alerts.usage("m1", "devbox", w.copy(level = 80, limit = w.limit.copy(percent = 81.0)), now) as AlertChange.Show
        assertEquals("Claude Code at 81% of its 5-hour session limit", near.alert.title)
        assertEquals(Alert.Kind.Limits, alert.kind)
    }

    // ---- herdr-usage itself, on a made-up home -----------------------------------------------------

    @Test
    fun herdrUsageReadsLoginsKeysAndSessions() {
        assumeTrue(python(), "python3 isn't installed")
        val dir = Files.createTempDirectory("herdr-usage").toFile()
        val asked = ConcurrentHashMap<String, String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun answer(path: String, body: String) = server.createContext(path) { ex ->
            asked[path] = ex.requestHeaders.getFirst("Authorization").orEmpty()
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        val t = System.currentTimeMillis() / 1000
        answer(
            "/api.anthropic.com/api/oauth/usage",
            """{"five_hour":{"utilization":82.0,"resets_at":"2026-10-18T08:59:59.9+00:00"},
               "limits":[{"kind":"session","group":"session","percent":82,"resets_at":"2026-10-18T08:59:59.939635+00:00"},
                         {"kind":"weekly_all","group":"weekly","percent":17,"resets_at":"2026-10-24T12:59:59+00:00"},
                         {"kind":"weekly_scoped","group":"weekly","percent":3,"resets_at":"2026-10-24T12:59:59+00:00","scope":{"model":{"display_name":"Fable"}}}]}""",
        )
        answer(
            "/chatgpt.com/backend-api/wham/usage",
            """{"plan_type":"plus","rate_limit":{"primary_window":{"used_percent":25,"limit_window_seconds":18000,"reset_at":${t + 3600}},
               "secondary_window":{"used_percent":61,"limit_window_seconds":604800,"reset_at":${t + 86400}}}}""",
        )
        answer("/api.deepseek.com/user/balance", """{"is_available":true,"balance_infos":[{"currency":"USD","total_balance":"7.63"}]}""")
        answer(
            "/api.z.ai/api/monitor/usage/quota/limit",
            """{"code":200,"msg":"Operation successful","success":true,"data":{"level":"PRO","limits":[""" +
                """{"unit":3,"type":"TOKENS_LIMIT","percentage":47,"nextResetTime":${(t + 7980) * 1000}},""" +
                """{"unit":6,"type":"TOKENS_LIMIT","percentage":23,"nextResetTime":${(t + 4 * 86400) * 1000}},""" +
                """{"unit":5,"type":"TIME_LIMIT","percentage":38,"currentValue":38,"usage":100,"remaining":62,"nextResetTime":${(t + 16 * 86400) * 1000}}]}}""",
        )
        server.start()
        try {
            val stamp = Instant.ofEpochSecond(t).toString()
            fun write(path: String, text: String) = File(dir, path).apply { parentFile.mkdirs(); writeText(text) }
            write(".claude/.credentials.json", """{"claudeAiOauth":{"accessToken":"tok-claude","expiresAt":${(t + 86400) * 1000},"subscriptionType":"max","rateLimitTier":"default_claude_max_5x"}}""")
            val wt = "/home/x/.herdr/worktrees/herdr-android/work-7-fix-it"
            val reply = """{"type":"assistant","cwd":"$wt","timestamp":"$stamp","message":{"id":"msg_1","model":"claude-opus-5-5","usage":{"input_tokens":100,"output_tokens":50,"cache_creation_input_tokens":10,"cache_read_input_tokens":9999}}}"""
            // One reply is written once per content block: counted once.
            write(".claude/projects/p/s.jsonl", "$reply\n$reply\n")
            val jwt = "x." + Base64.getUrlEncoder().withoutPadding().encodeToString("""{"exp":${t + 86400}}""".toByteArray()) + ".y"
            write(".codex/auth.json", """{"auth_mode":"chatgpt","tokens":{"access_token":"$jwt","account_id":"acc"}}""")
            write(
                ".codex/sessions/2026/10/17/rollout-1.jsonl",
                listOf(
                    """{"timestamp":"$stamp","type":"session_meta","payload":{"cwd":"/home/x/.herdr-projects/data/coordinator/default/chat"}}""",
                    """{"timestamp":"$stamp","type":"turn_context","payload":{"model":"gpt-6.1-sol"}}""",
                    """{"timestamp":"$stamp","type":"event_msg","payload":{"type":"token_count","info":{"total_token_usage":{"input_tokens":1200,"cached_input_tokens":400,"output_tokens":200}}}}""",
                    """{"timestamp":"$stamp","type":"event_msg","payload":{"type":"token_count","info":{"total_token_usage":{"input_tokens":1200,"cached_input_tokens":400,"output_tokens":200}}}}""",
                    """{"timestamp":"$stamp","type":"event_msg","payload":{"type":"token_count","info":{"total_token_usage":{"input_tokens":1700,"cached_input_tokens":400,"output_tokens":200}}}}""",
                ).joinToString("\n", postfix = "\n"),
            )
            write(".pi/agent/auth.json", """{"deepseek":{"type":"api_key","key":"!echo sk-deep"},"zai":{"type":"api_key","key":"sk-zai"},"llama.cpp":{"type":"api_key","key":"none"}}""")
            write(".pi/agent/models.json", """{"providers":{"llama.cpp":{"baseUrl":"http://127.0.0.1:9","api":"openai-completions"}}}""")
            write(
                ".pi/agent/sessions/--x--/s.jsonl",
                listOf(
                    """{"type":"session","cwd":"$wt"}""",
                    """{"type":"message","timestamp":"$stamp","message":{"role":"assistant","provider":"deepseek","model":"deepseek-flash","usage":{"input":200,"output":20,"cacheRead":5000,"cacheWrite":0,"cost":{"total":0.05}}}}""",
                    """{"type":"message","timestamp":"$stamp","message":{"role":"assistant","provider":"llama.cpp","model":"qwen3.8-27b","usage":{"input":70,"output":7,"cost":{"total":0}}}}""",
                ).joinToString("\n", postfix = "\n"),
            )
            write(".herdr-projects/data/tasks/herdr-android/7/task.json", """{"title":"Fix it"}""")
            val env = mapOf(
                "HOME" to dir.path, "XDG_CACHE_HOME" to File(dir, "cache").path, "XDG_DATA_HOME" to File(dir, "data").path,
                "HERDR_USAGE_API" to "http://127.0.0.1:${server.address.port}",
            )
            fun sh(command: String, input: String = "", extra: Map<String, String> = emptyMap()): CommandResult {
                val pb = ProcessBuilder("sh", "-c", command).directory(dir)
                pb.environment().putAll(env + extra)
                listOf("ANTHROPIC_API_KEY", "ANTHROPIC_ADMIN_KEY", "DEEPSEEK_API_KEY", "OPENROUTER_API_KEY", "OPENCODE_API_KEY", "ZAI_API_KEY", "GLM_API_KEY", "Z_AI_API_KEY", "CLAUDE_CONFIG_DIR", "CODEX_HOME",
                    "PI_CODING_AGENT_DIR", "HERDR_PROJECTS_DATA", "OPENCODE_GO_API_KEY").forEach {
                    pb.environment().remove(it)
                }
                val p = pb.start()
                p.outputStream.use { it.write(input.toByteArray()) }
                val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
                val err = p.errorStream.readBytes().toString(Charsets.UTF_8)
                assertTrue(p.waitFor(90, TimeUnit.SECONDS))
                return CommandResult(p.exitValue(), out, err)
            }
            // The app's client: it copies the script there first (the machine has none), then reads.
            val client = HerdrUsage.Client({ cmd, _ -> sh(cmd) }, { cmd, input, _ -> sh(cmd, input) }, "testbox")
            val r = runBlocking { client.read() }
            assertTrue(File(dir, ".local/share/herdr-usage/herdr-usage").exists())
            val by = r.providers.associateBy { it.id }

            val claude = assertNotNull(by["claude"])
            assertEquals("Max 5x", claude.plan)
            assertEquals(listOf("session" to 82.0, "weekly" to 17.0, "weekly-fable" to 3.0), claude.limits.map { it.id to it.percent })
            assertEquals("Weekly · Fable", claude.limits[2].name)
            assertEquals(1792313999L, claude.limits[0].resets)
            assertEquals("Bearer tok-claude", asked["/api.anthropic.com/api/oauth/usage"])
            // Input, output and cache writes; cache reads left out; the repeated line once.
            assertEquals(160L, claude.days.last().tokens)
            assertEquals(7, claude.days.size)
            assertEquals(listOf("herdr-android/7" to "Fix it"), claude.tasks.map { it.id to it.title })
            assertEquals("claude · claude-opus-5-5", claude.agents.single().name)

            val zai = assertNotNull(by["zai"])
            assertEquals(ProviderKind.Subscription, zai.kind)
            assertEquals("Pro", zai.plan)
            assertEquals(listOf("session" to 47.0, "weekly" to 23.0, "monthly" to 38.0), zai.limits.map { it.id to it.percent })
            assertEquals(listOf(18000L, 604800L, null), zai.limits.map { it.window })
            assertEquals(t + 7980, zai.limits[0].resets)
            assertEquals("Bearer sk-zai", asked["/api.z.ai/api/monitor/usage/quota/limit"])
            assertEquals("pi", zai.key)

            val codex = assertNotNull(by["codex"])
            assertEquals("Plus", codex.plan)
            assertEquals(listOf("session" to 25.0, "weekly" to 61.0), codex.limits.map { it.id to it.percent })
            assertEquals(listOf(18000L, 604800L), codex.limits.map { it.window })
            // Counted by how the session's total grew: 1000, nothing, then 500.
            assertEquals(1500L, codex.days.last().tokens)
            assertEquals("@coordinator", codex.tasks.single().id)
            assertEquals("codex · gpt-6.1-sol", codex.agents.single().name)

            val deepseek = assertNotNull(by["deepseek"])
            assertEquals(ProviderKind.Api, deepseek.kind)
            assertEquals("pi", deepseek.key)
            assertEquals("Bearer sk-deep", asked["/api.deepseek.com/user/balance"])
            assertEquals(7.63, deepseek.spend?.balance)
            assertEquals(0.05, deepseek.spend?.today)
            assertTrue(deepseek.spend!!.estimated)
            assertEquals(220L, deepseek.days.last().tokens)
            assertEquals(listOf("pi/deepseek", "omp/deepseek", "opencode/deepseek"), deepseek.match)

            val local = assertNotNull(by["local:llama.cpp"])
            assertEquals(ProviderKind.Local, local.kind)
            assertEquals(false, local.running)
            assertEquals(77L, local.days.last().tokens)

            // Read again: the providers aren't asked twice within minutes, and nothing is counted twice.
            asked.clear()
            val again = runBlocking { client.read() }
            assertTrue(asked.isEmpty(), "$asked")
            assertEquals(160L, again.providers.first { it.id == "claude" }.days.last().tokens)

            // Claude Code's login expired: it says so, and nothing is renewed (the file is left as it was).
            val expired = """{"claudeAiOauth":{"accessToken":"old","expiresAt":${(t - 60) * 1000},"subscriptionType":"pro"}}"""
            write(".claude/.credentials.json", expired)
            val stale = runBlocking {
                HerdrUsage.Client({ cmd, _ -> sh(cmd, extra = mapOf("HERDR_USAGE_TTL" to "0")) }, { cmd, input, _ -> sh(cmd, input) }, "testbox").limits()
            }
            assertTrue(stale.providers.first { it.id == "claude" }.error.contains("expired"))
            assertEquals(expired, File(dir, ".claude/.credentials.json").readText())
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    /** The clock ran fast for a while and was set right: what was cached then is stamped in the future. */
    @Test
    fun herdrUsageAsksAgainWhenItsCacheIsStampedInTheFuture() {
        assumeTrue(python(), "python3 isn't installed")
        val dir = Files.createTempDirectory("herdr-usage-clock").toFile()
        val asked = ConcurrentHashMap<String, Int>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api.anthropic.com/api/oauth/usage") { ex ->
            asked.merge("claude", 1, Int::plus)
            val bytes = """{"five_hour":{"utilization":82.0,"resets_at":"2026-10-18T08:59:59+00:00"}}""".toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        // Codex's usage API can't be asked here: its reading falls back on what its sessions wrote.
        server.createContext("/chatgpt.com/backend-api/wham/usage") { ex ->
            asked.merge("codex", 1, Int::plus)
            ex.sendResponseHeaders(503, -1)
            ex.close()
        }
        server.start()
        try {
            val t = System.currentTimeMillis() / 1000
            fun write(path: String, text: String) = File(dir, path).apply { parentFile.mkdirs(); writeText(text) }
            write(".claude/.credentials.json", """{"claudeAiOauth":{"accessToken":"tok","expiresAt":${(t + 86400) * 1000},"subscriptionType":"max"}}""")
            fun usage(vararg args: String): UsageReport {
                val pb = ProcessBuilder(listOf("python3", usageScript.path) + args).directory(dir)
                pb.environment().putAll(
                    mapOf(
                        "HOME" to dir.path, "XDG_CACHE_HOME" to File(dir, "cache").path, "XDG_DATA_HOME" to File(dir, "data").path,
                        "HERDR_USAGE_API" to "http://127.0.0.1:${server.address.port}",
                    ),
                )
                listOf("ANTHROPIC_API_KEY", "ANTHROPIC_ADMIN_KEY", "DEEPSEEK_API_KEY", "OPENROUTER_API_KEY", "OPENCODE_API_KEY", "ZAI_API_KEY", "GLM_API_KEY", "Z_AI_API_KEY", "CLAUDE_CONFIG_DIR", "CODEX_HOME",
                    "PI_CODING_AGENT_DIR", "HERDR_PROJECTS_DATA", "OPENCODE_GO_API_KEY", "HERDR_USAGE_TTL").forEach {
                    pb.environment().remove(it)
                }
                val p = pb.redirectErrorStream(true).start()
                val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
                assertTrue(p.waitFor(90, TimeUnit.SECONDS))
                return UsageReader.parse(out)
            }
            fun limits(vararg args: String) = usage("limits", *args)
            fun cache(at: Long, reading: String) = write("cache/herdr-usage/live.json", """{"claude":{"at":$at,"p":$reading}}""")
            val expired = """{"id":"claude","name":"Claude Code","kind":"subscription","error":"Claude Code's login has expired","readAt":%d}"""

            // Cached about two hours ahead of the clock: asked again, with or without --fresh, and kept under the real time.
            for (args in listOf(emptyArray(), arrayOf("--fresh"))) {
                asked.clear()
                cache(t + 6500, expired.format(t + 6500))
                val claude = limits(*args).providers.single { it.id == "claude" }
                assertEquals(1, asked["claude"], "asked again (${args.joinToString()})")
                assertEquals("", claude.error)
                assertEquals(listOf(82.0), claude.limits.map { it.percent })
                assertTrue(claude.readAt in t - 5..t + 60, "read at ${claude.readAt}, now $t")
                assertFalse(File(dir, "cache/herdr-usage/live.json").readText().contains("expired"))
            }

            // That answer is within its four minutes: the provider isn't asked twice.
            asked.clear()
            assertEquals(listOf(82.0), limits().providers.single { it.id == "claude" }.limits.map { it.percent })
            assertNull(asked["claude"])

            // So is one written a moment ago, and one a few seconds ahead (two clocks never agree to the second).
            for (at in listOf(t - 100, t + 30)) {
                cache(at, """{"id":"claude","name":"Claude Code","kind":"subscription","readAt":$at,"limits":[{"id":"session","name":"5-hour session","percent":11.0}]}""")
                assertEquals(listOf(11.0), limits().providers.single { it.id == "claude" }.limits.map { it.percent }, "cached at ${at - t}s")
                assertNull(asked["claude"])
            }

            // Past its four minutes it is asked again, as before.
            cache(t - 300, expired.format(t - 300))
            assertEquals("", limits().providers.single { it.id == "claude" }.error)
            assertEquals(1, asked["claude"])

            // The provider can't be asked: the reading from the future is kept as the last one, marked older, never dated ahead.
            File(dir, ".claude/.credentials.json").writeText("""{"claudeAiOauth":{"accessToken":"tok","expiresAt":${(t + 86400) * 1000}}}""")
            server.removeContext("/api.anthropic.com/api/oauth/usage")
            cache(t + 6500, """{"id":"claude","name":"Claude Code","kind":"subscription","readAt":${t + 6500},"limits":[{"id":"session","name":"5-hour session","percent":11.0}]}""")
            val kept = limits().providers.single { it.id == "claude" }
            assertTrue(kept.stale)
            assertEquals(listOf(11.0), kept.limits.map { it.percent })
            assertTrue(kept.readAt <= t + 60, "read at ${kept.readAt}, now $t")
            // But not an error from then (a login "expired" by the fast clock): it says why it can't be read now.
            cache(t + 6500, expired.format(t + 6500))
            val unread = limits().providers.single { it.id == "claude" }
            assertFalse(unread.error.contains("expired"), unread.error)
            assertTrue(unread.error.isNotEmpty())
            assertFalse(File(dir, "cache/herdr-usage/live.json").readText().contains("expired"))

            // Codex's limits as its sessions wrote them stand in for its usage API, but not ones stamped in the future.
            val jwt = "x." + Base64.getUrlEncoder().withoutPadding().encodeToString("""{"exp":${t + 86400}}""".toByteArray()) + ".y"
            write(".codex/auth.json", """{"auth_mode":"chatgpt","tokens":{"access_token":"$jwt"}}""")
            fun sessionLimits(at: Long) {
                File(dir, "cache/herdr-usage/live.json").delete()
                write("cache/herdr-usage/codex-limits.json", """[$at,{"primary":{"used_percent":40.0,"window_minutes":300,"resets_at":${t + 3600}}}]""")
            }
            sessionLimits(t - 600)
            val codex = limits().providers.single { it.id == "codex" }
            assertEquals(listOf(40.0), codex.limits.map { it.percent })
            assertEquals(t - 600, codex.readAt)
            sessionLimits(t + 6500)
            val ahead = limits().providers.single { it.id == "codex" }
            assertTrue(ahead.limits.isEmpty(), "${ahead.limits}")
            assertTrue(ahead.error.isNotEmpty())

            // Reading the sessions: one written while the clock ran fast doesn't outrank the one written since.
            fun session(name: String, at: Long, percent: Double) = write(
                ".codex/sessions/2026/11/14/rollout-$name.jsonl",
                """{"timestamp":"${Instant.ofEpochSecond(at)}","type":"event_msg","payload":{"type":"token_count","info":{"total_token_usage":{"input_tokens":1000,"cached_input_tokens":0,"output_tokens":200,"total_tokens":1200}},"rate_limits":{"primary":{"used_percent":$percent,"window_minutes":300,"resets_at":${t + 3600}}}}}""" + "\n",
            )
            session("fast-clock", t + 6500, 90.0)
            session("since", t - 600, 40.0)
            File(dir, "cache/herdr-usage").deleteRecursively()
            val read = usage("read").providers.single { it.id == "codex" }
            assertEquals(listOf(40.0), read.limits.map { it.percent })
            assertEquals(t - 600, read.readAt)
            assertTrue(File(dir, "cache/herdr-usage/codex-limits.json").readText().startsWith("[${t - 600}"))
            // With only the fast clock's session left, its limits aren't kept on disk.
            File(dir, ".codex/sessions/2026/11/14/rollout-since.jsonl").delete()
            File(dir, "cache/herdr-usage/live.json").delete()
            write("cache/herdr-usage/codex-limits.json", """[${t + 6500},{"primary":{"used_percent":90.0,"window_minutes":300}}]""")
            assertTrue(usage("read").providers.single { it.id == "codex" }.limits.isEmpty())
            assertFalse(File(dir, "cache/herdr-usage/codex-limits.json").exists())
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    @Test
    fun zaiHandlesEdgeCasePayloads() {
        assumeTrue(python(), "python3 isn't installed")
        val dir = Files.createTempDirectory("herdr-usage-zai").toFile()
        var body = ""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api.z.ai/api/monitor/usage/quota/limit") { ex ->
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            fun read(payload: String): UsageReport {
                body = payload
                File(dir, "cache/herdr-usage/live.json").delete()
                val pb = ProcessBuilder(listOf("python3", usageScript.path, "read")).directory(dir)
                pb.environment().putAll(
                    mapOf(
                        "HOME" to dir.path, "XDG_CACHE_HOME" to File(dir, "cache").path, "XDG_DATA_HOME" to File(dir, "data").path,
                        "HERDR_USAGE_API" to "http://127.0.0.1:${server.address.port}",
                        "ZAI_API_KEY" to "sk-zai-env",
                    ),
                )
                listOf("ANTHROPIC_API_KEY", "ANTHROPIC_ADMIN_KEY", "DEEPSEEK_API_KEY", "OPENROUTER_API_KEY", "OPENCODE_API_KEY",
                    "GLM_API_KEY", "Z_AI_API_KEY", "CLAUDE_CONFIG_DIR", "CODEX_HOME", "PI_CODING_AGENT_DIR", "HERDR_PROJECTS_DATA",
                    "OPENCODE_GO_API_KEY", "HERDR_USAGE_TTL").forEach { pb.environment().remove(it) }
                val p = pb.redirectErrorStream(true).start()
                val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
                assertTrue(p.waitFor(90, TimeUnit.SECONDS))
                return UsageReader.parse(out)
            }

            // Null limits: clean provider error, no crash.
            val nullLimits = read("""{"code":200,"success":true,"data":{"level":"PRO","limits":null}}""").providers.single { it.id == "zai" }
            assertEquals(ProviderKind.Subscription, nullLimits.kind)
            assertEquals("\$ZAI_API_KEY", nullLimits.key)
            assertTrue(nullLimits.error.contains("limits"), nullLimits.error)
            assertTrue(nullLimits.limits.isEmpty())

            // API-level refusal with HTTP 200: surfaces the API's message.
            val refused = read("""{"code":401,"success":false,"msg":"Invalid API key","data":null}""").providers.single { it.id == "zai" }
            assertEquals("Invalid API key", refused.error)

            // Malformed entries skipped; 0% preserved; non-numeric/negative reset times ignored; underscore plan formatted.
            val mixed = read(
                """{"code":200,"success":true,"data":{"level":"  coding_pro  ","limits":[""" +
                    """null,"bad",{"unit":[3],"percentage":10},{"unit":true,"percentage":10},{"unit":99,"percentage":10},""" +
                    """{"unit":3,"percentage":null},{"unit":3,"percentage":"bad"},{"unit":3,"percentage":true},""" +
                    """{"unit":3,"percentage":0,"nextResetTime":"soon"},""" +
                    """{"unit":6,"percentage":12.5,"nextResetTime":-1000}]}}""",
            ).providers.single { it.id == "zai" }
            assertEquals("", mixed.error)
            assertEquals("Coding Pro", mixed.plan)
            assertEquals(listOf("session" to 0.0, "weekly" to 12.5), mixed.limits.map { it.id to it.percent })
            assertEquals(listOf<Long?>(null, null), mixed.limits.map { it.resets })

            // Blank or non-string level leaves plan empty.
            val noPlan = read("""{"code":200,"success":true,"data":{"level":"   ","limits":[{"unit":5,"percentage":9}]}}""").providers.single { it.id == "zai" }
            assertEquals("", noPlan.plan)
            assertEquals(listOf("monthly" to 9.0), noPlan.limits.map { it.id to it.percent })
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    // ---- herdr-push's warnings -----------------------------------------------------------------------

    @Test
    fun herdrPushWarnsAtEachMarkOnce() {
        assumeTrue(python(), "python3 isn't installed")
        val dir = Files.createTempDirectory("herdr-push-usage").toFile()
        val received = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/up") { ex ->
            received += ex.requestBody.readBytes().toString(Charsets.UTF_8)
            ex.sendResponseHeaders(200, -1)
            ex.close()
        }
        server.start()
        try {
            val fake = File(dir, "fake").apply { mkdirs() }
            val herdr = File(fake, "herdr").apply { writeText("#!/bin/sh\necho '{\"result\":{\"snapshot\":{\"agents\":[]}}}'\n"); setExecutable(true) }
            // Claude's 5-hour session (its % and when it resets), and a rolling estimated window once there is one.
            val percent = File(fake, "percent").apply { writeText("50") }
            val resets = File(fake, "resets")
            val rolling = File(fake, "rolling")
            val hour = System.currentTimeMillis() / 1000 + 3600
            resets.writeText("$hour")
            val usage = File(fake, "usage").apply {
                writeText(
                    """
                    #!/usr/bin/env python3
                    import json, os
                    d = '${fake.path}'
                    lim = {'id': 'session', 'name': '5-hour session', 'percent': float(open(d + '/percent').read())}
                    r = int(open(d + '/resets').read())
                    if r: lim['resets'] = r
                    lims = [lim]
                    if os.path.exists(d + '/rolling'):
                        lims.append({'id': 'week', 'name': 'Weekly (est.)', 'percent': float(open(d + '/rolling').read()), 'estimated': True})
                    print(json.dumps({'ok': True, 'providers': [{'id': 'claude', 'name': 'Claude Code', 'limits': lims}]}))
                    """.trimIndent() + "\n",
                )
                setExecutable(true)
            }
            val env = mapOf(
                "HOME" to dir.path, "HERDR_PUSH_HOME" to File(dir, "state").path, "HERDR_PUSH_HEALTH_EVERY" to "0",
                "HERDR_PUSH_USAGE_EVERY" to "0.01", "HERDR_PUSH_USAGE" to usage.path, "HERDR_PUSH_BOARD_EVERY" to "1",
            )
            fun sh(command: String, input: String = ""): Int {
                val pb = ProcessBuilder("sh", "-c", command).directory(dir)
                pb.environment().putAll(env)
                pb.environment().remove("HERDR_SOCKET_PATH")
                val p = pb.start()
                p.outputStream.use { it.write(input.toByteArray()) }
                p.inputStream.readBytes()
                val err = p.errorStream.readBytes().toString(Charsets.UTF_8)
                assertTrue(p.waitFor(60, TimeUnit.SECONDS))
                if (err.isNotBlank()) System.err.println(err)
                return p.exitValue()
            }
            assertEquals(0, sh(HerdrPush.installCommand(), HerdrPush.script))
            val key = PushSeal.newKey()
            val sub = HerdrPush.subscription(HerdrPush.subscriberId("phone1", "m1"), "Pixel", "http://127.0.0.1:${server.address.port}/up", key, "default", herdr.path)
            assertEquals(0, sh(HerdrPush.command("subscribe"), sub))
            fun once() { Thread.sleep(30); assertEquals(0, sh(HerdrPush.command("once"))) }
            fun events(i: Int) = assertNotNull(PushMessages.open(received[i], mapOf("m1" to key))).second.events
            // Every limit told so far: which, and at what mark (0: the warning comes down).
            fun told() = received.indices.flatMap { i -> events(i).filterIsInstance<PushEvent.Usage>().map { "${it.limit.id} ${it.level}" } }

            once()
            assertTrue(received.isEmpty())
            percent.writeText("82"); once(); once()
            assertEquals(listOf("session 80"), told())
            // Under the mark and over it again in the same window: nothing new, nothing taken down.
            percent.writeText("70"); once()
            percent.writeText("83"); once()
            assertEquals(listOf("session 80"), told())
            percent.writeText("96"); once()
            percent.writeText("100"); once(); once()
            assertEquals(listOf("session 80", "session 95", "session 100"), told())
            // A new window (it resets at another time): the notification comes down.
            resets.writeText("${hour + 18000}"); percent.writeText("4"); once()
            assertEquals(listOf("session 80", "session 95", "session 100", "session 0"), told())
            // A reading taken before its own reset time, still at 85% after it (herdr-usage's cache): the window is over all the same.
            val soon = System.currentTimeMillis() / 1000 + 2
            resets.writeText("$soon"); percent.writeText("85"); once()
            assertEquals("session 80", told().last())
            while (System.currentTimeMillis() / 1000 <= soon) Thread.sleep(100)
            once()
            assertEquals("session 0", told().last())
            // A rolling window (no reset time) hovering around 80% is told once; it comes down only well under it.
            resets.writeText("${hour + 36000}"); percent.writeText("3")
            val before = told().size
            rolling.writeText("82"); once()
            rolling.writeText("75"); once()
            rolling.writeText("83"); once()
            assertEquals(listOf("week 80"), told().drop(before))
            rolling.writeText("60"); once()
            rolling.writeText("81"); once()
            assertEquals(listOf("week 80", "week 0", "week 80"), told().drop(before))
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    @Test
    fun clientDoesNotInstallWhenDisallowed() = runBlocking {
        var installed = false
        val client = HerdrUsage.Client(
            run = { _, _ -> CommandResult(HerdrUsage.MISSING_EXIT, "", "") },
            runWithInput = { _, _, _ -> installed = true; CommandResult(0, "", "") },
            label = "testbox",
            allowInstall = false,
        )
        val r = client.read()
        assertEquals(0L, r.at)
        assertTrue(r.providers.isEmpty())
        assertTrue(!installed)
    }
}
