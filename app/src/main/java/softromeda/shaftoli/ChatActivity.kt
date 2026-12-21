package softromeda.shaftoli

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.Message
import softromeda.shaftoli.databinding.ActivityChatBinding
import softromeda.shaftoli.databinding.ItemMessageBinding

/**
 * Chat between the applicant and the recruiter of one application. While the screen is open it
 * checks for new messages every few seconds; when it is closed, a push notification announces them.
 */
class ChatActivity : AppCompatActivity() {
    private lateinit var binding: ActivityChatBinding
    private val adapter = MessagesAdapter()
    private var applicationId = 0L
    private var messages: List<Message> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        applicationId = intent.getLongExtra(EXTRA_APPLICATION, 0)
        if (applicationId == 0L) {
            finish()
            return
        }
        binding.recyclerMessages.adapter = adapter
        (binding.recyclerMessages.layoutManager as LinearLayoutManager).stackFromEnd = true
        binding.btnSend.setOnClickListener { send() }

        lifecycleScope.launch {
            attempt { api.application(applicationId) }.onSuccess { detail ->
                val application = detail.application
                val iAmRecruiter = session.userId == application.recruiterId
                binding.txtChatName.text = if (iAmRecruiter) application.applicantName else application.company
                binding.txtChatJob.text = application.jobTitle
            }
        }

        // Poll only while the screen is visible.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    refresh()
                    delay(POLL_MILLIS)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        visibleApplicationId = applicationId
    }

    override fun onPause() {
        super.onPause()
        if (visibleApplicationId == applicationId) visibleApplicationId = 0
    }

    private suspend fun refresh() {
        val afterId = messages.lastOrNull()?.id ?: 0L
        attempt { api.messages(applicationId, afterId) }
            .onSuccess { newer -> if (afterId == 0L || newer.isNotEmpty()) append(newer) }
            .onFailure { if (messages.isEmpty()) showError(it) }
        binding.progress.isVisible = false
        binding.txtEmptyChat.isVisible = messages.isEmpty()
    }

    private fun append(newer: List<Message>) {
        val known = messages.map { it.id }.toSet()
        messages = (messages + newer.filter { it.id !in known }).sortedBy { it.id }
        adapter.submitList(messages) {
            if (messages.isNotEmpty()) binding.recyclerMessages.scrollToPosition(messages.size - 1)
        }
        binding.txtEmptyChat.isVisible = messages.isEmpty()
    }

    private fun send() {
        val text = binding.txtMessage.text.toString().trim()
        if (text.isEmpty()) return
        binding.btnSend.isEnabled = false
        lifecycleScope.launch {
            attempt { api.sendMessage(applicationId, text) }
                .onSuccess {
                    binding.txtMessage.text = null
                    append(listOf(it))
                }
                .onFailure { showError(it) }
            binding.btnSend.isEnabled = true
        }
    }

    private fun showError(error: Throwable) {
        Snackbar.make(binding.root, Account.errorMessage(this, error), Snackbar.LENGTH_LONG).show()
    }

    private class MessagesAdapter : ListAdapter<Message, MessagesAdapter.Holder>(Diff) {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

        class Holder(private val row: ItemMessageBinding) : RecyclerView.ViewHolder(row.root) {
            fun bind(message: Message) {
                val context = row.root.context
                row.txtBody.text = message.body
                row.txtTime.text = Dates.short(message.createdAt)
                row.messageRow.gravity = if (message.mine) Gravity.END else Gravity.START
                (row.bubble.layoutParams as LinearLayout.LayoutParams).gravity =
                    if (message.mine) Gravity.END else Gravity.START
                row.bubble.setBackgroundResource(if (message.mine) R.drawable.bg_bubble_mine else R.drawable.bg_bubble_theirs)
                val textColor = ContextCompat.getColor(
                    context, if (message.mine) R.color.brand_on_primary else R.color.brand_on_primary_container
                )
                row.txtBody.setTextColor(textColor)
                row.txtTime.setTextColor(textColor)
            }
        }

        private object Diff : DiffUtil.ItemCallback<Message>() {
            override fun areItemsTheSame(oldItem: Message, newItem: Message) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: Message, newItem: Message) = oldItem == newItem
        }
    }

    companion object {
        private const val EXTRA_APPLICATION = "applicationId"
        private const val POLL_MILLIS = 5_000L

        /** The conversation on screen right now, so its pushes don't ring. */
        @Volatile
        var visibleApplicationId = 0L

        fun intent(context: Context, applicationId: Long): Intent =
            Intent(context, ChatActivity::class.java).putExtra(EXTRA_APPLICATION, applicationId)
    }
}
