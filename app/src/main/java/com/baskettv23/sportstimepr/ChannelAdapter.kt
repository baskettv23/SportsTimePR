package com.baskettv23.sportstimepr

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView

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

    fun currentItems(): List<Channel> = items

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val logo: ImageView = v.findViewById(R.id.logo)
        val name: TextView = v.findViewById(R.id.name)
        val sub: TextView = v.findViewById(R.id.sub)
        val fav: TextView = v.findViewById(R.id.fav)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val c = items[position]
        (h.itemView as MaterialCardView).setCardBackgroundColor(surfaceColor)
        h.name.text = c.name
        h.sub.text = "${c.category.emoji} ${c.category.label}"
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

class CategoryAdapter(
    private val onClick: (Sport) -> Unit
) : RecyclerView.Adapter<CategoryAdapter.VH>() {

    private var items: List<Pair<Sport, Int>> = emptyList()
    var surfaceColor: Int = 0xFF151B26.toInt()

    fun submit(list: List<Pair<Sport, Int>>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: TextView = v.findViewById(R.id.icon)
        val label: TextView = v.findViewById(R.id.label)
        val count: TextView = v.findViewById(R.id.count)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_category, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val (s, n) = items[position]
        (h.itemView as MaterialCardView).setCardBackgroundColor(surfaceColor)
        h.icon.text = s.emoji
        h.icon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(s.color)
        }
        h.label.text = s.label
        h.count.text = if (n == 1) "1 canal" else "$n canales"
        h.itemView.setOnClickListener { onClick(s) }
    }
}
