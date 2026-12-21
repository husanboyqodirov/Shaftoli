package softromeda.shaftoli

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import softromeda.shaftoli.api.Application
import softromeda.shaftoli.databinding.RecNotifyRowBinding

/** Applications sent to a recruiter: vacancy, applicant, date, status and unread messages. */
class RecNotifyAdapter(
    context: Context,
    items: List<Application>
) : ArrayAdapter<Application>(context, R.layout.rec_notify_row, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView?.let { RecNotifyRowBinding.bind(it) }
            ?: RecNotifyRowBinding.inflate(LayoutInflater.from(context), parent, false)
        val item = getItem(position) ?: return row.root

        row.imgProfile.setImageResource(
            if (item.gender == "Male") R.drawable.profile_male else R.drawable.profile_female
        )
        row.txtRecNotTitle.text = item.jobTitle
        row.txtRecNotApplicant.text = item.applicantName
        row.txtRecNotDate.text = Dates.date(item.createdAt)
        row.txtRecNotStatus.setText(StatusUi.label(item.status))
        row.txtRecNotStatus.setTextColor(ContextCompat.getColor(context, StatusUi.color(item.status)))
        row.txtUnread.showCount(item.unreadCount)
        return row.root
    }
}
