package softromeda.shaftoli

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import softromeda.shaftoli.databinding.WelcomeSliderBinding

class WelcomeActivity : AppCompatActivity() {
    private lateinit var binding: WelcomeSliderBinding
    private val layouts = intArrayOf(R.layout.slide_1, R.layout.slide_2, R.layout.slide_3, R.layout.slide_4)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val user = Firebase.auth.currentUser
        if (user != null) {
            routeSignedInUser(user.uid, user.isEmailVerified)
            return
        }
        if (!isFirstTimeAppStart()) {
            openLogin()
            return
        }

        binding = WelcomeSliderBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding(top = false)

        binding.viewPager.adapter = MyAdapter(layouts)
        TabLayoutMediator(binding.dotsLayout, binding.viewPager) { tab, position ->
            tab.contentDescription = getString(R.string.page_of, position + 1, layouts.size)
        }.attach()

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val last = position == layouts.size - 1
                binding.btnNext.setText(if (last) R.string.start else R.string.next)
                binding.btnSkip.visibility = if (last) View.INVISIBLE else View.VISIBLE
            }
        })

        binding.btnNext.setOnClickListener {
            val next = binding.viewPager.currentItem + 1
            if (next < layouts.size) binding.viewPager.currentItem = next else openLogin()
        }
        binding.btnSkip.setOnClickListener { openLogin() }
    }

    /** Sends a signed-in user to their home screen, checking Firestore when the role isn't cached. */
    private fun routeSignedInUser(uid: String, verified: Boolean) {
        if (!verified) {
            // Accounts must confirm their email before they can use the app.
            Firebase.auth.signOut()
            openLogin()
            return
        }
        val cached = UserRole.fromPref(Prefs.of(this).getString(Prefs.USER_TYPE, null))
        if (cached != null) {
            startActivity(Account.homeIntent(this, cached))
            finish()
            return
        }
        Account.resolveRole(
            uid,
            onResult = { role, profile ->
                if (role == null) {
                    Firebase.auth.signOut()
                    openLogin()
                } else {
                    Account.remember(this, role, profile)
                    startActivity(Account.homeIntent(this, role))
                    finish()
                }
            },
            onError = { openLogin() }
        )
    }

    private fun isFirstTimeAppStart(): Boolean =
        Prefs.of(this).getBoolean(Prefs.APP_START, true)

    private fun openLogin() {
        Prefs.of(this).edit { putBoolean(Prefs.APP_START, false) }
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
