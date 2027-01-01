package com.makefunstuff.herdr.ui.agents

import com.makefunstuff.herdr.core.chat.BlockedPrompt
import com.makefunstuff.herdr.core.chat.OptionRole
import com.makefunstuff.herdr.core.shepherdr.V2Checks
import com.makefunstuff.herdr.core.shepherdr.V2Diff
import com.makefunstuff.herdr.core.shepherdr.V2Evidence
import com.makefunstuff.herdr.core.shepherdr.V2EvidenceBody
import com.makefunstuff.herdr.core.shepherdr.V2PrAnswer
import com.makefunstuff.herdr.core.shepherdr.V2PrCheck
import com.makefunstuff.herdr.core.shepherdr.V2PullRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionStackTest {
    @Test
    fun negativeScopeIsNotAGrant() {
        val p = BlockedPrompt.parse(" Allow it?\n\n→ Allow once\n  No, don't ask again for this project\n")!!
        assertNull(p.grantIndex())
        assertTrue(!p.isScopedOption(1))
    }

    @Test
    fun bareCommandIsAPermissionEvenWithoutAHeader() {
        val p = BlockedPrompt.parse(" git push\n Do you want to proceed?\n ❯ 1. Yes\n  2. No\n")!!
        assertTrue(p.hasCommand)
        assertTrue(isPermission(p))
    }

    @Test
    fun sessionDescriptionIsAScopeForTheGuard() {
        val base = BlockedPrompt.parse(" Allow the extension to run git push?\n\n→ Allow\n  Deny\n")!!
        val p = base.copy(options = base.options.mapIndexed { i, option -> if (i == 0) option.copy(description = "For the session") else option })
        assertEquals(0, p.grantIndex())
        assertTrue(p.isScopedOption(0))
        assertTrue(isPermission(p))
        assertTrue(shouldGuardAlways(p, 0))
    }

    @Test
    fun plainDirectionMenuIsNotAPermission() {
        val p = BlockedPrompt.parse(" Which direction should we go?\n\n→ Left\n  Right\n")!!
        assertTrue(p.complete)
        assertTrue(!isPermission(p))
        assertEquals(2, p.options.size)
    }

    @Test
    fun permanentYesUsesTheGuardedGrantPath() {
        val p = BlockedPrompt.parse(" Bash command\n git push\n\n Do you want to proceed?\n ❯ 1. Yes, allow this command permanently\n  2. No\n")!!
        assertEquals(OptionRole.Always, p.role(0))
        assertEquals(0, p.grantIndex())
        assertNull(p.approveIndex)
        assertTrue(shouldGuardAlways(p, 0))
        assertTrue(!isOneTimeApproval(p, 0))
    }

    @Test
    fun projectAndUnknownScopesAreNotDirectApprovals() {
        val project = BlockedPrompt.parse(" Allow for this project?\n\n→ Allow for this project\n  No\n")!!
        assertTrue(project.isScopedOption(0))
        assertNull(project.directApproveIndex)
        assertTrue(shouldGuardAlways(project, 0))
        val unknown = BlockedPrompt.parse(" Allow for somewhere else?\n\n→ Allow for somewhere else\n  No\n")!!
        assertTrue(unknown.isAmbiguousApproval(0))
        assertNull(unknown.directApproveIndex)
    }

    @Test
    fun unknownPermissionLabelRequiresExplicitReview() {
        val p = BlockedPrompt.parse(" Bash command\n git push\n Allow it?\n→ Allow for somewhere else\n  No\n")!!
        assertTrue(p.requiresExplicitReview(0))
        assertNull(p.directApproveIndex)
        assertTrue(shouldGuardAlways(p, 0))
    }

    @Test
    fun permissionModelQuestionIsSimpleAndActionable() {
        val p = BlockedPrompt.parse(" Which permission model should we use?\n→ Roles\n  Groups\n")!!
        assertTrue(isSimplePrompt(p))
        assertTrue(!isPermission(p))
        assertTrue(!shouldGuardAlways(p, 0))
        assertTrue(!shouldGuardAlways(p, 1))
    }

    @Test
    fun blanketFutureGrantIsNotDirectlyActionable() {
        val p = BlockedPrompt.parse(" Bash command\n git status\n Allow all future git commands?\n→ Yes\n  No\n")!!
        assertTrue(p.requiresExplicitReview(0))
        assertNull(p.directApproveIndex)
    }

    @Test
    fun ordinaryFrequencyChoiceIsSimpleAndActionable() {
        val p = BlockedPrompt.parse(" How often should we log?\n→ Always\n  Never\n")!!
        assertTrue(isSimplePrompt(p))
        assertTrue(!isPermission(p))
        assertTrue(!shouldGuardAlways(p, 0))
        assertTrue(!shouldGuardAlways(p, 1))
    }

    @Test
    fun unknownPermissionDescriptionRequiresExplicitReview() {
        val p = BlockedPrompt.parse(" Bash command\n git push\n Allow it?\n→ Yes\n    Allows all commands in this directory\n  No\n")!!
        assertTrue(p.requiresExplicitReview(0))
        assertNull(p.directApproveIndex)
        assertTrue(shouldGuardAlways(p, 0))
    }

    @Test
    fun requestLevelScopeGuardsGenericYes() {
        val p = BlockedPrompt.parse(" Always allow git push for this project?\n\n→ Yes\n  No\n")!!
        assertTrue(p.requestScoped)
        assertTrue(p.isScopedOption(0))
        assertNull(p.directApproveIndex)
        assertTrue(shouldGuardAlways(p, 0))
    }

    @Test
    fun scopedFirstMenuStillFindsTheOneTimeApproval() {
        val p = BlockedPrompt.parse(" Bash command\n git push\n\n Allow it?\n\n→ Allow for this project\n  Allow once\n  Deny\n")!!
        assertEquals(1, p.directApproveIndex)
        assertTrue(p.yesNo)
        assertTrue(isOneTimeApproval(p, 1))
        assertTrue(!isOneTimeApproval(p, 0))
    }

    @Test
    fun aLongQueueSharesItsSegments() {
        // One a decision while they fit.
        assertEquals(5 to 2, queueSegments(current = 1, total = 5))
        assertEquals(12 to 12, queueSegments(current = 11, total = 12))
        // 91 decisions: twelve segments, the first filled at once and the last only at the end.
        assertEquals(MAX_QUEUE_SEGMENTS to 1, queueSegments(current = 0, total = 91))
        assertEquals(MAX_QUEUE_SEGMENTS to 6, queueSegments(current = 44, total = 91))
        assertEquals(MAX_QUEUE_SEGMENTS to 11, queueSegments(current = 82, total = 91))
        assertEquals(MAX_QUEUE_SEGMENTS to 12, queueSegments(current = 90, total = 91))
        assertEquals(0 to 0, queueSegments(current = 0, total = 0))
    }

    @Test
    fun acceptNeedsTheBoardToAgreeOnTheDisplayedPr() {
        val url = "https://github.com/acme/widgets/pull/142"
        val ok = V2PrAnswer(pr = V2PullRequest(number = 142, url = url, add = 3))
        assertEquals(null, prAcceptProblem(url, ok))
        assertEquals(null, prAcceptProblem("pr:142", ok))
        assertEquals(null, prAcceptProblem("", ok))
        assertEquals(null, prAcceptProblem("", null))
        // Failed lookup, a board that says no PR, and a different PR all block.
        assertEquals(PrAcceptProblem.Unverified, prAcceptProblem(url, null))
        assertEquals(PrAcceptProblem.Unverified, prAcceptProblem(url, V2PrAnswer(error = "GitHub didn't answer")))
        assertEquals(PrAcceptProblem.Missing, prAcceptProblem(url, V2PrAnswer(why = "This task has no pull request.")))
        assertEquals(PrAcceptProblem.Unverified, prAcceptProblem(url, V2PrAnswer()))
        assertEquals(PrAcceptProblem.Conflict, prAcceptProblem(url, V2PrAnswer(pr = V2PullRequest(number = 143, url = "https://github.com/acme/widgets/pull/143"))))
        // A lookup whose number and link disagree is a conflict even against a number-only card.
        val inconsistent = V2PrAnswer(pr = V2PullRequest(number = 142, url = "https://github.com/acme/widgets/pull/143"))
        assertEquals(PrAcceptProblem.Conflict, prAcceptProblem("#142", inconsistent))
        assertEquals(PrAcceptProblem.Conflict, prAcceptProblem("pr:142", inconsistent))
        // A non-PR github.com link is not a PR in either the lookup or the card.
        val issue = V2PullRequest(number = 142, url = "https://github.com/acme/widgets/issues/142")
        assertEquals(PrAcceptProblem.Conflict, prAcceptProblem(url, V2PrAnswer(pr = issue)))
        assertEquals(PrAcceptProblem.Conflict, prAcceptProblem("#142", V2PrAnswer(pr = issue)))
        assertEquals(PrAcceptProblem.Conflict, prAcceptProblem("https://github.com/acme/widgets/issues/142", ok))
        assertTrue("non-PR github link as lookup", resolveDecisionPr("#142", V2PrAnswer(pr = issue)).conflict)
        // #142 or pr:142 against a lookup with (or without) a link is not a conflict; a bare
        // lookup without a URL only compares its number.
        assertEquals("pr:142", resolveDecisionPr("#142", V2PrAnswer(pr = V2PullRequest(number = 142))).link)
        assertTrue(!resolveDecisionPr("#142", V2PrAnswer(pr = V2PullRequest(number = 142, url = ""))).conflict)
        assertTrue(!resolveDecisionPr("pr:142", ok).conflict)
        assertTrue(!resolveDecisionPr("142", V2PrAnswer(pr = V2PullRequest(number = 142))).conflict)
        // An empty expected PR (the card showed none) has nothing to verify.
        assertEquals(null, prAcceptProblem("", V2PrAnswer(why = "This task has no pull request.")))
    }

    @Test
    fun twoLookupsNamingDifferentPullRequestsConflict() {
        val github = V2PullRequest(number = 142, url = "https://github.com/acme/widgets/pull/142", add = 86)
        val moved = V2PrAnswer(pr = V2PullRequest(number = 143, url = "https://github.com/acme/widgets/pull/143", add = 3))
        val conflict = combinePrLookups(github, moved)
        assertTrue(conflict.conflict)
        assertNull(conflict.answer)
        // The same number in another repository is another pull request too.
        assertTrue(combinePrLookups(github, V2PrAnswer(pr = V2PullRequest(number = 142, url = "https://github.com/acme/gadgets/pull/142"))).conflict)
        // A record whose own number and link disagree is a conflict, even when the other agrees with its number.
        val selfInconsistent = combinePrLookups(github, V2PrAnswer(pr = V2PullRequest(number = 142, url = "https://github.com/acme/widgets/pull/143")))
        assertTrue("self-inconsistent board record", selfInconsistent.conflict)
        assertNull(selfInconsistent.answer)
        assertTrue(combinePrLookups(github.copy(number = 142, url = "https://github.com/acme/widgets/pull/143"), V2PrAnswer(pr = github)).conflict)
        // A github.com URL that isn't this PR's link is not silently ignored.
        assertTrue(combinePrLookups(github, V2PrAnswer(pr = V2PullRequest(number = 142, url = "https://github.com/acme/widgets/issues/142"))).conflict)
        assertTrue(combinePrLookups(github, V2PrAnswer(pr = V2PullRequest(number = 142, url = "https://gitlab.com/acme/widgets/pull/142"))).conflict)
        // Agreeing, GitHub's own record is the one shown; alone, each is.
        val same = combinePrLookups(github, V2PrAnswer(pr = V2PullRequest(number = 142, url = "https://github.com/acme/widgets/pull/142", add = 1)))
        assertTrue(!same.conflict)
        assertEquals(86, same.answer?.pr?.add)
        assertEquals(3, combinePrLookups(null, moved).answer?.pr?.add)
        assertEquals(142, combinePrLookups(github, V2PrAnswer(why = "No pull request")).answer?.pr?.number)
        assertEquals("No pull request", combinePrLookups(null, V2PrAnswer(why = "No pull request")).answer?.why)
    }

    @Test
    fun numberedOnlyOverviewStillRequiresPrLookup() {
        val complete = V2EvidenceBody(diff = V2Diff(), checks = V2Checks(state = "passed", text = "All passed"))
        assertTrue(needsPrLookup("#142", complete))
        assertTrue(needsPrLookup("142", complete))
        assertTrue(!needsPrLookup("https://github.com/acme/widgets/pull/142", complete))
    }

    @Test
    fun prLookupSuppliesIdentityOnlyWhenItDoesNotConflict() {
        val url = "https://github.com/acme/widgets/pull/142"
        val lookup = V2PrAnswer(pr = V2PullRequest(number = 142, url = url, add = 4, del = 2))
        val fromLookup = resolveDecisionPr("", lookup)
        assertEquals("142", fromLookup.number)
        assertEquals(url, fromLookup.link)
        assertTrue(!fromLookup.conflict)

        val conflict = resolveDecisionPr(url, V2PrAnswer(pr = V2PullRequest(number = 143, url = "https://github.com/acme/widgets/pull/143", add = 99)))
        assertEquals("142", conflict.number)
        assertEquals(url, conflict.link)
        assertTrue(conflict.conflict)

        val same = resolveDecisionPr(url, lookup)
        assertTrue(!same.conflict)
        assertEquals(url, same.link)

        val inconsistent = resolveDecisionPr(url, V2PrAnswer(pr = V2PullRequest(number = 142, url = "https://github.com/acme/widgets/pull/143")))
        assertTrue(inconsistent.conflict)
        assertEquals("142", inconsistent.number)
        assertEquals(url, inconsistent.link)

        val noLookupUrl = resolveDecisionPr(url, V2PrAnswer(pr = V2PullRequest(number = 142)))
        assertTrue(!noLookupUrl.conflict)
        assertEquals(url, noLookupUrl.link)

        val bare = resolveDecisionPr("142", lookup)
        assertTrue(!bare.conflict)
        assertEquals("142", bare.number)
        val bareHash = resolveDecisionPr("#142", lookup)
        assertTrue(!bareHash.conflict)
        val bareConflict = resolveDecisionPr("#143", lookup)
        assertTrue(bareConflict.conflict)
    }

    @Test
    fun checksStatesAndPrFallbackAreDistinct() {
        val failed = V2Evidence(evidence = V2EvidenceBody(checks = V2Checks(state = "failed", text = "")))
        assertEquals("Failed", decisionChecksText(failed, null))
        val pr = V2PrAnswer(pr = V2PullRequest(checks = listOf(V2PrCheck(name = "test", state = "fail"))))
        assertEquals("1 failed", decisionChecksText(null, pr))
        val unknown = V2Evidence(evidence = V2EvidenceBody(checks = V2Checks(state = "unknown", text = "")))
        assertEquals("1 failed", decisionChecksText(unknown, pr))
    }

    @Test
    fun scopedLabelIsClassifiedFromTheOptionItself() {
        val p = BlockedPrompt.parse(" Allow it?\n\n→ Allow for this session\n  Allow for future sessions\n  Deny\n")!!
        assertEquals(0, p.grantIndex())
        assertTrue(p.isScopedOption(0))
        assertTrue(p.isScopedOption(1))
        assertTrue(!p.isScopedOption(2))
    }
}
