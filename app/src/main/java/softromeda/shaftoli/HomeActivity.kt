package softromeda.shaftoli

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.IdRes
import androidx.annotation.MenuRes
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import softromeda.shaftoli.databinding.ActivityBottomNavBinding

/**
 * Shared home screen with a bottom navigation bar. Subclasses list their tabs; the first tab
 * opens on launch and the selected tab survives rotation.
 */
abstract class HomeActivity : AppCompatActivity() {
    protected lateinit var binding: ActivityBottomNavBinding

    @get:MenuRes
    protected abstract val menuRes: Int

    /** Maps each menu item id to the screen it opens. */
    protected abstract val tabs: Map<Int, () -> Fragment>

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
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
        }
    }

    private fun showTab(@IdRes itemId: Int) {
        val create = tabs[itemId] ?: return
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.nav_fragment, create(), itemId.toString())
            .commit()
    }
}
