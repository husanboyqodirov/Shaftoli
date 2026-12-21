package softromeda.shaftoli

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import softromeda.shaftoli.databinding.WelcomeSliderBinding
import softromeda.shaftoli.push.Push

class WelcomeActivity : AppCompatActivity() {
    private lateinit var binding: WelcomeSliderBinding
    private val layouts = intArrayOf(R.layout.slide_1, R.layout.slide_2, R.layout.slide_3, R.layout.slide_4)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // A signed-in user goes straight to their home screen, together with the
        // notification they tapped, if any.
        val role = session.role
        if (session.isSignedIn && role != null) {
            startActivity(Push.forwardTarget(intent, Account.homeIntent(this, role)))
            finish()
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

    private fun isFirstTimeAppStart(): Boolean =
        Prefs.of(this).getBoolean(Prefs.APP_START, true)

    private fun openLogin() {
        Prefs.of(this).edit { putBoolean(Prefs.APP_START, false) }
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
