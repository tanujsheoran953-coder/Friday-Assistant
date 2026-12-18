package com.friday.assistant

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val meta: String = ""
)

class ChatAdapter(private val items: MutableList<ChatMessage>) :
    RecyclerView.Adapter<ChatAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val root: LinearLayout = view.findViewById(R.id.msgRoot)
        val bubble: LinearLayout = view.findViewById(R.id.msgBubble)
        val sender: TextView = view.findViewById(R.id.tvSender)
        val message: TextView = view.findViewById(R.id.tvMessage)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chat_message, parent, false)
        return ViewHolder(v)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        if (item.isUser) {
            holder.root.gravity = Gravity.END
            holder.bubble.setBackgroundResource(R.drawable.bg_user_bubble)
            holder.sender.text = "BOSS"
        } else {
            holder.root.gravity = Gravity.START
            holder.bubble.setBackgroundResource(R.drawable.bg_friday_bubble)
            holder.sender.text = if (item.meta.isNotEmpty()) "F.R.I.D.A.Y.  •  ${item.meta}" else "F.R.I.D.A.Y."
        }
        holder.message.text = item.text
    }

    override fun getItemCount(): Int = items.size

    fun addMessage(msg: ChatMessage) {
        items.add(msg)
        notifyItemInserted(items.size - 1)
    }
}
