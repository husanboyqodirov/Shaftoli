package softromeda.shaftoli

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import softromeda.shaftoli.databinding.RecNotifyRowBinding

class RecNotifyAdapter(
    context: Context,
    items: List<RecNotifyModel>
) : ArrayAdapter<RecNotifyModel>(context, R.layout.rec_notify_row, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView?.let { RecNotifyRowBinding.bind(it) }
            ?: RecNotifyRowBinding.inflate(LayoutInflater.from(context), parent, false)
        val item = getItem(position) ?: return row.root

        row.imgProfile.setImageResource(
            if (item.applicantGender == "Male") R.drawable.profile_male else R.drawable.profile_female
        )
        row.txtRecNotTitle.text = item.title
        row.txtRecNotApplicant.text = item.applicantName
        row.txtRecNotDate.text = item.date
        return row.root
    }
}
