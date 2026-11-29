package com.baskettv23.sportstimepr

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class ChannelAdapter(
    private val onClick: (Channel) -> Unit,
    private val onLongClick: (Channel) -> Unit,
    private val isFav: (Channel) -> Boolean
) : RecyclerView.Adapter<ChannelAdapter.VH>() {

    private var items: List<Channel> = emptyList()
    var surfaceColor: Int = 0xFF151B26.toInt()

    fun submit(list: List<Channel>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val logo: ImageView = v.findViewById(R.id.logo)
        val name: TextView = v.findViewById(R.id.name)
        val sub: TextView = v.findViewById(R.id.sub)
        val stripe: View = v.findViewById(R.id.stripe)
        val fav: TextView = v.findViewById(R.id.fav)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val c = items[position]
        (h.itemView as? com.google.android.material.card.MaterialCardView)?.setCardBackgroundColor(surfaceColor)
        h.name.text = c.name
        val grp = if (c.group.isNotBlank()) " · ${c.group}" else ""
        h.sub.text = "${c.category.emoji} ${c.category.label}$grp"
        h.stripe.setBackgroundColor(c.category.color)
        h.fav.visibility = if (isFav(c)) View.VISIBLE else View.GONE
        Glide.with(h.logo)
            .load(c.logo)
            .placeholder(R.drawable.ic_tv)
            .error(R.drawable.ic_tv)
            .fallback(R.drawable.ic_tv)
            .fitCenter()
            .into(h.logo)
        h.itemView.setOnClickListener { onClick(c) }
        h.itemView.setOnLongClickListener { onLongClick(c); true }
    }
}
