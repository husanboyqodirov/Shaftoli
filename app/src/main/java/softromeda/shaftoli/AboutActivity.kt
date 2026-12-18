package softromeda.shaftoli

import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.text.inSpans
import softromeda.shaftoli.databinding.ActivityAboutBinding

class AboutActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        // The multicoloured logo text, built with spans instead of parsing HTML.
        val parts = listOf(
            "SH" to R.color.logo_1, "AF" to R.color.logo_2,
            "TO" to R.color.logo_3, "LI" to R.color.logo_4
        )
        binding.txtAppTitle.text = SpannableStringBuilder().apply {
            parts.forEach { (text, color) ->
                inSpans(ForegroundColorSpan(ContextCompat.getColor(this@AboutActivity, color))) { append(text) }
            }
        }
        binding.txtAppTitle.contentDescription = getString(R.string.app_name)
    }
}
