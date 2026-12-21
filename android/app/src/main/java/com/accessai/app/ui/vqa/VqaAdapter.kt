package com.accessai.app.ui.vqa

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.accessai.app.databinding.ItemVqaTurnBinding

class VqaAdapter : ListAdapter<VqaTurn, VqaAdapter.TurnViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TurnViewHolder {
        val binding = ItemVqaTurnBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return TurnViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TurnViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class TurnViewHolder(
        private val binding: ItemVqaTurnBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(turn: VqaTurn) {
            binding.tvTurnQuestion.text = turn.question
            binding.tvTurnAnswer.text = turn.answer
            binding.root.contentDescription = "Question: ${turn.question}. Answer: ${turn.answer}"
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<VqaTurn>() {
            override fun areItemsTheSame(oldItem: VqaTurn, newItem: VqaTurn): Boolean = oldItem == newItem
            override fun areContentsTheSame(oldItem: VqaTurn, newItem: VqaTurn): Boolean = oldItem == newItem
        }
    }
}
