package softromeda.shaftoli

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import softromeda.shaftoli.databinding.ItemPostsBinding

class JobPostsAdapter(
    private val onClick: (JobItem) -> Unit,
    private val onLongClick: ((JobItem) -> Unit)? = null
) : ListAdapter<JobItem, JobPostsAdapter.ViewHolder>(Diff) {

    fun submit(items: List<JobItem>) = submitList(items)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(ItemPostsBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.bind(item.model)
        holder.itemView.setOnClickListener { onClick(item) }
        if (onLongClick != null) {
            holder.itemView.setOnLongClickListener {
                onLongClick.invoke(item)
                true
            }
        } else {
            holder.itemView.setOnLongClickListener(null)
        }
    }

    class ViewHolder(private val binding: ItemPostsBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(job: Model) {
            binding.txtTitle.text = job.jobsTitle
            binding.txtCorporate.text = job.jobsCompany
            binding.txtLocation.text = job.jobsLocation
            binding.txtSalary.text = job.jobsSalary
            binding.txtWorkingTime.text = job.jobsTime
            binding.txtEducation.text = job.jobsEducation
            binding.txtCategories.text = job.jobCategories
            binding.txtJobTimestamp.text = job.jobCreated

            binding.txtLocation.visibility = if (job.jobsLocation.isBlank()) View.GONE else View.VISIBLE
            binding.txtEducation.visibility = if (job.jobsEducation.isBlank()) View.GONE else View.VISIBLE
            binding.txtJobTimestamp.visibility = if (job.jobCreated.isBlank()) View.GONE else View.VISIBLE

            val favorite = job.viewID == "favs"
            binding.imgStar.visibility = if (favorite) View.VISIBLE else View.GONE
            binding.txtCategories.visibility =
                if (favorite || job.jobCategories.isBlank()) View.GONE else View.VISIBLE
        }
    }

    private object Diff : DiffUtil.ItemCallback<JobItem>() {
        override fun areItemsTheSame(oldItem: JobItem, newItem: JobItem) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: JobItem, newItem: JobItem) = oldItem == newItem
    }
}
