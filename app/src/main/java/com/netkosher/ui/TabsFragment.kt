package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.netkosher.NetKosherApp
import com.netkosher.R
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.data.TabItem
import com.netkosher.databinding.FragmentTabsBinding
import com.netkosher.databinding.ItemTabCardBinding
import android.graphics.BitmapFactory
import java.io.File

class TabsFragment : Fragment() {

    private var _binding: FragmentTabsBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { (requireActivity().application as NetKosherApp).prefs }
    private val repository by lazy { (requireActivity().application as NetKosherApp).repository }
    private var tabs: List<TabItem> = emptyList()
    private var activeTabId: Long = -1L

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTabsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        binding.btnBack.setOnClickListener {
            (activity as? MainActivity)?.showBrowser()
        }
        binding.btnNewTab.setOnClickListener {
            (activity as? MainActivity)?.showBrowser(prefs.homepage)
        }

        loadTabs()
    }

    private fun loadTabs() {
        tabs = repository.loadTabs()
        activeTabId = repository.loadActiveTabId()

        if (tabs.isEmpty()) {
            binding.emptyState.visibility = View.VISIBLE
            binding.tabsRecyclerView.visibility = View.GONE
        } else {
            binding.emptyState.visibility = View.GONE
            binding.tabsRecyclerView.visibility = View.VISIBLE
            binding.tabsRecyclerView.layoutManager = LinearLayoutManager(requireContext())
            binding.tabsRecyclerView.adapter = TabsAdapter(tabs, activeTabId,
                onTabClick = { tab ->
                    (activity as? MainActivity)?.showBrowser(tab.url)
                },
                onCloseClick = { position ->
                    val updated = tabs.toMutableList()
                    updated.removeAt(position)
                    repository.saveTabs(updated)
                    tabs = updated
                    if (updated.isEmpty()) {
                        binding.emptyState.visibility = View.VISIBLE
                        binding.tabsRecyclerView.visibility = View.GONE
                    } else {
                        binding.tabsRecyclerView.adapter?.notifyItemRemoved(position)
                    }
                }
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class TabsAdapter(
    private val tabs: List<TabItem>,
    private val activeTabId: Long,
    private val onTabClick: (TabItem) -> Unit,
    private val onCloseClick: (Int) -> Unit
) : androidx.recyclerview.widget.RecyclerView.Adapter<TabsAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemTabCardBinding) : androidx.recyclerview.widget.RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTabCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val tab = tabs[position]
        holder.binding.tabTitle.text = if (tab.title.isNotBlank()) tab.title else tab.url
        holder.binding.tabUrl.text = tab.url

        // Show thumbnail preview if available
        val previewPath = tab.thumbnailPath
        if (!previewPath.isNullOrBlank()) {
            val f = File(previewPath)
            if (f.exists()) {
                val bmp = BitmapFactory.decodeFile(previewPath)
                holder.binding.tabPreview.visibility = View.VISIBLE
                holder.binding.tabPreview.setImageBitmap(bmp)
                holder.binding.tabFavicon.visibility = View.GONE
            } else {
                holder.binding.tabPreview.visibility = View.GONE
                holder.binding.tabFavicon.visibility = View.VISIBLE
            }
        } else {
            holder.binding.tabPreview.visibility = View.GONE
            holder.binding.tabFavicon.visibility = View.VISIBLE
        }

        if (tab.id == activeTabId) {
            holder.binding.root.setCardBackgroundColor(holder.binding.root.context.getColor(R.color.primary_light))
        } else {
            holder.binding.root.setCardBackgroundColor(holder.binding.root.context.getColor(R.color.surface))
        }

        holder.binding.root.setOnClickListener { onTabClick(tab) }
        holder.binding.btnCloseTab.setOnClickListener { onCloseClick(position) }
    }

    override fun getItemCount(): Int = tabs.size
}
