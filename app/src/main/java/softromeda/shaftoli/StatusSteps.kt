package softromeda.shaftoli

import android.content.res.ColorStateList
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import softromeda.shaftoli.api.Status
import softromeda.shaftoli.api.StatusEvent
import softromeda.shaftoli.databinding.ViewStatusStepsBinding

/**
 * Shows where an application stands: Applied, Reviewed, Interview, Offer. Steps it reached are
 * colored and show the day they happened; a rejection is spelled out underneath.
 */
object StatusSteps {
    fun bind(ui: ViewStatusStepsBinding, status: String, history: List<StatusEvent>) {
        val context = ui.root.context
        val views = listOf(ui.stepApplied, ui.stepReviewed, ui.stepInterview, ui.stepOffer)
        val reached = history.map { it.status }.toSet() + status
        val furthest = Status.STEPS.indexOfLast { it in reached }.coerceAtLeast(0)
        val rejected = status == Status.REJECTED

        Status.STEPS.forEachIndexed { index, step ->
            val view = views[index]
            val done = index <= furthest
            val date = history.lastOrNull { it.status == step }?.createdAt?.let { Dates.date(it) }.orEmpty()
            val label = context.getString(StatusUi.label(step))
            view.text = if (done && date.isNotBlank()) "$label\n$date" else label
            val color = ContextCompat.getColor(
                context,
                when {
                    !done -> R.color.status_future
                    step == Status.OFFER -> R.color.status_accepted
                    else -> R.color.status_progress
                }
            )
            TextViewCompat.setCompoundDrawableTintList(view, ColorStateList.valueOf(color))
            view.setTypeface(null, if (index == furthest && !rejected) Typeface.BOLD else Typeface.NORMAL)
            view.alpha = if (done) 1f else 0.7f
        }

        ui.txtStatusNote.isVisible = rejected
        if (rejected) {
            val date = history.lastOrNull { it.status == Status.REJECTED }?.createdAt?.let { Dates.date(it) }.orEmpty()
            ui.txtStatusNote.text = if (date.isBlank()) context.getString(R.string.status_rejected)
            else context.getString(R.string.status_rejected_on, date)
            ui.txtStatusNote.setTextColor(ContextCompat.getColor(context, R.color.status_rejected))
        }
    }
}
