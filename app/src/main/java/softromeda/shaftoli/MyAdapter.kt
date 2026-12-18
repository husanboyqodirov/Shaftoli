package softromeda.shaftoli

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.LayoutRes
import androidx.recyclerview.widget.RecyclerView

/** Shows one static layout per page of the welcome slider. */
class MyAdapter(@LayoutRes private val layouts: IntArray) :
    RecyclerView.Adapter<MyAdapter.PageHolder>() {

    class PageHolder(view: View) : RecyclerView.ViewHolder(view)

    override fun getItemViewType(position: Int): Int = layouts[position]

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder =
        PageHolder(LayoutInflater.from(parent.context).inflate(viewType, parent, false))

    override fun onBindViewHolder(holder: PageHolder, position: Int) = Unit

    override fun getItemCount(): Int = layouts.size
}
