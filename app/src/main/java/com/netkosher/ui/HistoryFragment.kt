package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.netkosher.NetKosherApp
import com.netkosher.R
import com.netkosher.data.HistoryItem
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.FragmentHistoryBinding
import kotlinx.coroutines.launch

class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { PrefsManager(requireContext()) }
    private val repository by lazy { (requireActivity().application as NetKosherApp).repository }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        binding.btnBack.setOnClickListener {
            (activity as? MainActivity)?.showBrowser()
        }
        binding.btnClear.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch { repository.clearHistory() }
        }

        val adapter = HistoryAdapter(prefs.language) { item ->
            (activity as? MainActivity)?.showBrowser(item.url)
        }
        binding.recyclerView.adapter = adapter
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())

        repository.history.observe(viewLifecycleOwner) { items ->
            adapter.submitList(items)
            binding.emptyState.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class HistoryAdapter(
    private val language: String,
    private val onClick: (HistoryItem) -> Unit
) : androidx.recyclerview.widget.ListAdapter<HistoryItem, HistoryAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(view: View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
        private val title: android.widget.TextView = view.findViewById(R.id.tvTitle)
        private val url: android.widget.TextView = view.findViewById(R.id.tvUrl)
        private val time: android.widget.TextView = view.findViewById(R.id.tvTime)

        fun bind(item: HistoryItem) {
            title.text = item.title
            url.text = item.url
            time.text = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",
                java.util.Locale(language)).format(java.util.Date(item.timestamp))
            itemView.setOnClickListener { onClick(item) }
        }
    }

    object DiffCallback : androidx.recyclerview.widget.DiffUtil.ItemCallback<HistoryItem>() {
        override fun areItemsTheSame(old: HistoryItem, newItem: HistoryItem) = old.timestamp == newItem.timestamp
        override fun areContentsTheSame(old: HistoryItem, newItem: HistoryItem) = old == newItem
    }
}
