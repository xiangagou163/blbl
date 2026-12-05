package blbl.cat3399.feature.dynamic

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.core.image.ImageLoader
import blbl.cat3399.core.image.ImageUrl
import blbl.cat3399.core.ui.ThemeColor
import blbl.cat3399.core.ui.cloneInUserScale
import blbl.cat3399.databinding.ItemFollowingBinding
import com.google.android.material.R as MaterialR

class FollowingAdapter(
    private val onClick: (FollowingUi) -> Unit,
) : RecyclerView.Adapter<FollowingAdapter.Vh>() {
    data class FollowingUi(
        val mid: Long,
        val name: String,
        val avatarUrl: String?,
        val showRecentUpdateDot: Boolean = false,
        val isAll: Boolean = false,
    )

    private val items = ArrayList<FollowingUi>()
    private var selectedMid: Long = MID_ALL

    init {
        setHasStableIds(true)
    }

    fun invalidateSizing() {
        if (itemCount <= 0) return
        notifyItemRangeChanged(0, itemCount)
    }

    fun submit(list: List<FollowingUi>, selected: Long = MID_ALL) {
        val prevSelected = selectedMid
        selectedMid = selected
        if (items == list) {
            notifySelectionChanged(prevSelected, selected)
            return
        }

        val oldItems = items.toList()
        val newItems = list.toList()
        val diff =
            DiffUtil.calculateDiff(
                object : DiffUtil.Callback() {
                    override fun getOldListSize(): Int = oldItems.size

                    override fun getNewListSize(): Int = newItems.size

                    override fun areItemsTheSame(
                        oldPosition: Int,
                        newPosition: Int,
                    ): Boolean = oldItems[oldPosition].mid == newItems[newPosition].mid

                    override fun areContentsTheSame(
                        oldPosition: Int,
                        newPosition: Int,
                    ): Boolean = oldItems[oldPosition] == newItems[newPosition]
                },
            )
        items.clear()
        items.addAll(newItems)
        diff.dispatchUpdatesTo(this)
        notifySelectionChanged(prevSelected, selected)
    }

    private fun notifySelectionChanged(prevSelected: Long, selected: Long) {
        if (prevSelected == selected) return
        val prevPos = items.indexOfFirst { it.mid == prevSelected }
        val newPos = items.indexOfFirst { it.mid == selected }
        if (prevPos >= 0) notifyItemChanged(prevPos)
        if (newPos >= 0 && newPos != prevPos) notifyItemChanged(newPos)
    }

    override fun getItemId(position: Int): Long = items[position].mid

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh {
        val binding =
            ItemFollowingBinding.inflate(
                LayoutInflater.from(parent.context).cloneInUserScale(parent.context),
                parent,
                false,
            )
        return Vh(binding)
    }

    override fun onBindViewHolder(holder: Vh, position: Int) =
        holder.bind(items[position], items[position].mid == selectedMid, onClick)

    override fun getItemCount(): Int = items.size

    class Vh(private val binding: ItemFollowingBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: FollowingUi, selected: Boolean, onClick: (FollowingUi) -> Unit) {
            binding.tvName.text = item.name
            val ctx = binding.root.context
            val primaryText = ThemeColor.resolve(ctx, MaterialR.attr.colorOnSurface, blbl.cat3399.R.color.blbl_text)
            val secondaryText = ThemeColor.resolve(ctx, android.R.attr.textColorSecondary, blbl.cat3399.R.color.blbl_text_secondary)
            if (item.isAll) {
                binding.ivAvatar.setImageResource(blbl.cat3399.R.drawable.ic_all)
                binding.ivAvatar.imageTintList =
                    android.content.res.ColorStateList.valueOf(
                        primaryText,
                    )
            } else {
                binding.ivAvatar.imageTintList = null
                ImageLoader.loadInto(binding.ivAvatar, ImageUrl.avatar(item.avatarUrl))
            }
            binding.vAvatarUpdateDot.isVisible = !item.isAll && item.showRecentUpdateDot
            binding.vSelected.visibility = if (selected) android.view.View.VISIBLE else android.view.View.GONE
            binding.root.isSelected = selected
            binding.tvName.setTextColor(
                if (selected) primaryText else secondaryText,
            )
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    companion object {
        const val MID_ALL: Long = -1L
    }
}
