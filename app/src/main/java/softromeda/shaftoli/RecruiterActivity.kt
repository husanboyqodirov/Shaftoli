package softromeda.shaftoli

import androidx.fragment.app.Fragment

class RecruiterActivity : HomeActivity() {
    override val menuRes = R.menu.nav_menu_recruiter

    override val tabs: Map<Int, () -> Fragment> = mapOf(
        R.id.navRecJobPosts to { RecJobPostFrag() },
        R.id.navRecVacancy to { RecVacancyFrag() },
        R.id.navRecNotification to { RecNotificationsFrag() },
        R.id.navRecProfile to { RecProfileFrag() }
    )
}
