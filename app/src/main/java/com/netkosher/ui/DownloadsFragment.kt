package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.netkosher.NetKosherApp
import com.netkosher.R
import com.netkosher.data.DownloadItem
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.FragmentDownloadsBinding

class DownloadsFragment : Fragment() {

    private var _binding: FragmentDownloadsBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { PrefsManager(requireContext()) }
    private val repository by lazy { (requireActivity().application as NetKosherApp).repository }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDownloadsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        binding.btnBack.setOnClickListener {
            (activity as? MainActivity)?.showBrowser()
        }

        val adapter = DownloadsAdapter(prefs.language) { item -> openFile(item) }
        binding.recyclerView.adapter = adapter
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())

        repository.downloads.observe(viewLifecycleOwner) { items ->
            adapter.submitList(items)
            binding.emptyState.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun openFile(item: DownloadItem) {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
            val uri = androidx.core.content.FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider",
                java.io.File(item.filePath)
            )
            intent.setDataAndType(uri, item.mimeType.ifEmpty { "*/*" })
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(intent)
        } catch (e: Exception) {
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class DownloadsAdapter(
    private val language: String,
    private val onClick: (DownloadItem) -> Unit
) : androidx.recyclerview.widget.ListAdapter<DownloadItem, DownloadsAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_download, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(view: View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
        private val fileName: android.widget.TextView = view.findViewById(R.id.tvFileName)
        private val url: android.widget.TextView = view.findViewById(R.id.tvUrl)
        private val time: android.widget.TextView = view.findViewById(R.id.tvTime)

        fun bind(item: DownloadItem) {
            fileName.text = item.fileName
            url.text = item.url
            time.text = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",
                java.util.Locale(language)).format(java.util.Date(item.timestamp))
            itemView.setOnClickListener { onClick(item) }
        }
    }

    object DiffCallback : androidx.recyclerview.widget.DiffUtil.ItemCallback<DownloadItem>() {
        override fun areItemsTheSame(old: DownloadItem, newItem: DownloadItem) = old.timestamp == newItem.timestamp
        override fun areContentsTheSame(old: DownloadItem, newItem: DownloadItem) = old == newItem
    }
}
