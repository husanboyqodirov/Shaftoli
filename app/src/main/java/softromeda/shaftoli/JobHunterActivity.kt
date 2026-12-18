package softromeda.shaftoli

import androidx.fragment.app.Fragment

class JobHunterActivity : HomeActivity() {
    override val menuRes = R.menu.nav_menu_hunter

    override val tabs: Map<Int, () -> Fragment> = mapOf(
        R.id.navHunterJobs to { HunterJobsFrag() },
        R.id.navHunterSearch to { HunterSearchFrag() },
        R.id.navHunterMessages to { HunterFavoritesFrag() },
        R.id.navHunterNotification to { HunterNotificationsFrag() },
        R.id.navHunterProfile to { HunterProfileFrag() }
    )
}
