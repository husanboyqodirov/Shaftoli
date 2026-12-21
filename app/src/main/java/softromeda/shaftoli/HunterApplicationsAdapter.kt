package softromeda.shaftoli

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import softromeda.shaftoli.api.Application
import softromeda.shaftoli.databinding.HunterNotifyRowBinding

/** A job seeker's applications: vacancy, company, date, status and unread messages. */
class HunterApplicationsAdapter(
    context: Context,
    items: List<Application>
) : ArrayAdapter<Application>(context, R.layout.hunter_notify_row, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView?.let { HunterNotifyRowBinding.bind(it) }
            ?: HunterNotifyRowBinding.inflate(LayoutInflater.from(context), parent, false)
        val item = getItem(position) ?: return row.root

        row.txtHunNotTitle.text = item.jobTitle
        row.txtHunNotRec.text = item.company
        row.txtHunNotDate.text = Dates.date(item.createdAt)
        row.txtHunNotStatus.setText(StatusUi.label(item.status))
        row.txtHunNotStatus.setTextColor(ContextCompat.getColor(context, StatusUi.color(item.status)))
        row.txtUnread.showCount(item.unreadCount)
        return row.root
    }
}

/** Shows a small count of unread messages, or nothing when there are none. */
fun android.widget.TextView.showCount(count: Int) {
    visibility = if (count > 0) View.VISIBLE else View.GONE
    text = if (count > 99) "99+" else count.toString()
    contentDescription = resources.getQuantityString(R.plurals.unread_messages, count, count)
}
