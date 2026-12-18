package softromeda.shaftoli

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import softromeda.shaftoli.databinding.HunterNotifyRowBinding

class HunterApplicationsAdapter(
    context: Context,
    items: List<HunterApplicationsModel>
) : ArrayAdapter<HunterApplicationsModel>(context, R.layout.hunter_notify_row, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView?.let { HunterNotifyRowBinding.bind(it) }
            ?: HunterNotifyRowBinding.inflate(LayoutInflater.from(context), parent, false)
        val item = getItem(position) ?: return row.root

        row.txtHunNotTitle.text = item.title
        row.txtHunNotRec.text = item.recName
        row.txtHunNotDate.text = item.date
        row.txtHunNotStatus.text = item.status
        val color = when (item.status) {
            ApplicationStatus.ACCEPTED -> R.color.status_accepted
            ApplicationStatus.REJECTED -> R.color.status_rejected
            else -> R.color.status_waiting
        }
        row.txtHunNotStatus.setTextColor(ContextCompat.getColor(context, color))
        return row.root
    }
}
