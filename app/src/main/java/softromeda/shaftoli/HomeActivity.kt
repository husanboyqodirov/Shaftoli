package softromeda.shaftoli

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.IdRes
import androidx.annotation.MenuRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import softromeda.shaftoli.databinding.ActivityBottomNavBinding
import softromeda.shaftoli.push.Push

/**
 * Shared home screen with a bottom navigation bar. Subclasses list their tabs; the first tab
 * opens on launch and the selected tab survives rotation. It also asks for permission to show
 * notifications, and opens the screen of a notification the user tapped.
 */
abstract class HomeActivity : AppCompatActivity() {
    protected lateinit var binding: ActivityBottomNavBinding

    @get:MenuRes
    protected abstract val menuRes: Int

    /** Maps each menu item id to the screen it opens. */
    protected abstract val tabs: Map<Int, () -> Fragment>

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (!session.isSignedIn) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        binding = ActivityBottomNavBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // The bottom bar pads itself for the navigation bar; the rest of the screen needs the top.
        binding.root.applySystemBarPadding(bottom = false)

        binding.bottomNavView.inflateMenu(menuRes)
        binding.bottomNavView.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        // Tapping the open tab again reloads it.
        binding.bottomNavView.setOnItemReselectedListener { item -> showTab(item.itemId) }

        if (savedInstanceState == null) {
            binding.bottomNavView.selectedItemId = binding.bottomNavView.menu.getItem(0).itemId
            Push.openTarget(this, intent)
            refreshAccount()
            askForNotificationsOnce()
        }
        Push.registerWithBackend(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Push.openTarget(this, intent)
    }

    private fun showTab(@IdRes itemId: Int) {
        val create = tabs[itemId] ?: return
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.nav_fragment, create(), itemId.toString())
            .commit()
    }

    /** Keeps the cached role and field in step with the server. A failure here is harmless. */
    private fun refreshAccount() {
        lifecycleScope.launch {
            attempt { api.me() }.onSuccess { session.update(it) }
        }
    }

    /** Android 13 and later need permission for notifications. Ask once; the user can change it in Settings. */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val prefs = Prefs.of(this)
        if (prefs.getBoolean(ASKED_NOTIFICATIONS, false)) return
        prefs.edit { putBoolean(ASKED_NOTIFICATIONS, true) }
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val ASKED_NOTIFICATIONS = "askedNotifications"
    }
}
