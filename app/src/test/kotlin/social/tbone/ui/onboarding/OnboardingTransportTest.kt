package social.tbone.ui.onboarding
import org.junit.Assert.*
import org.junit.Test
class OnboardingTransportTest {
    @Test fun noAccountMethodStartsBeforeTransportCommit() {
        assertFalse(onboardingTransportReady(false, false))
        assertFalse(onboardingTransportReady(false, true))
        assertFalse(onboardingTransportReady(true, true))
        assertTrue(onboardingTransportReady(true, false))
    }
}
