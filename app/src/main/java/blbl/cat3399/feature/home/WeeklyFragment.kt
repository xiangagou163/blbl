package blbl.cat3399.feature.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import blbl.cat3399.R
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.api.BiliApiException
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.AppToast
import blbl.cat3399.core.ui.DpadGridController
import blbl.cat3399.core.ui.FocusTreeUtils
import blbl.cat3399.core.ui.GridSpanPolicy
import blbl.cat3399.core.ui.TabSwitchFocusTarget
import blbl.cat3399.core.ui.postIfAlive
import blbl.cat3399.core.ui.requestFocusAdapterPositionReliable
import blbl.cat3399.core.ui.requestFocusFirstItemOrSelfAfterRefresh
import blbl.cat3399.databinding.FragmentWeeklyBinding
import blbl.cat3399.feature.following.openUpDetailFromVideoCard
import blbl.cat3399.feature.video.VideoCardActionController
import blbl.cat3399.feature.video.VideoCardAdapter
import blbl.cat3399.feature.video.VideoCardDismissBehavior
import blbl.cat3399.feature.video.buildVideoCardPlaybackHandle
import blbl.cat3399.feature.video.openVideoDetailFromPlaybackHandle
import blbl.cat3399.feature.video.openVideoFromPlaybackHandle
import blbl.cat3399.feature.video.removeVideoCardAndRestoreFocus
import blbl.cat3399.ui.RefreshKeyHandler
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class WeeklyFragment : Fragment(), RefreshKeyHandler, TabSwitchFocusTarget {
    private var _binding: FragmentWeeklyBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: VideoCardAdapter
    private var dpadGridController: DpadGridController? = null
    private var initialLoadTriggered = false
    private var isLoading = false
    private var requestToken = 0
    private var lastFocusedAdapterPosition: Int? = null
    private var pendingFocusFromTab = false
    private var pendingFocusFromContentSwitch = false
    private var pendingFocusFromBackToTab0 = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentWeeklyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val actionController =
            VideoCardActionController(
                context = requireContext(),
                scope = viewLifecycleOwner.lifecycleScope,
                dismissBehavior = VideoCardDismissBehavior.LocalNotInterested,
                onOpenDetail = { _, position -> openDetail(position) },
                onOpenUp = { card -> openUpDetailFromVideoCard(card) },
                onCardRemoved = { stableKey ->
                    _binding?.recycler?.removeVideoCardAndRestoreFocus(
                        adapter = adapter,
                        stableKey = stableKey,
                        isAlive = { _binding != null && isResumed },
                    )
                },
            )
        adapter =
            VideoCardAdapter(
                onClick = { _, position ->
                    requireContext().openVideoFromPlaybackHandle(
                        playbackHandle = playbackHandle(),
                        position = position,
                        openDetailBeforePlay = BiliClient.prefs.playerOpenDetailBeforePlay,
                    )
                },
                onLongClick = { card, _ ->
                    openUpDetailFromVideoCard(card)
                    true
                },
                actionDelegate = actionController,
            )
        binding.recycler.adapter = adapter
        binding.recycler.setHasFixedSize(true)
        binding.recycler.layoutManager = GridLayoutManager(requireContext(), spanCountForWidth())
        (binding.recycler.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false

        dpadGridController?.release()
        dpadGridController =
            DpadGridController(
                recyclerView = binding.recycler,
                callbacks =
                    object : DpadGridController.Callbacks {
                        override fun onTopEdge(): Boolean = focusSelectedTabIfAvailable()

                        override fun onLeftEdge(): Boolean = false

                        override fun onRightEdge() = Unit

                        override fun canLoadMore(): Boolean = false

                        override fun loadMore() = Unit
                    },
                config =
                    DpadGridController.Config(
                        isEnabled = { _binding != null && isResumed },
                        enableCenterLongPressToLongClick = true,
                    ),
            ).also { it.install() }

        binding.swipeRefresh.setOnRefreshListener { loadWeekly() }
    }

    override fun onResume() {
        super.onResume()
        (binding.recycler.layoutManager as? GridLayoutManager)?.spanCount = spanCountForWidth()
        if (!initialLoadTriggered) {
            initialLoadTriggered = true
            binding.swipeRefresh.isRefreshing = true
            loadWeekly()
        }
        maybeConsumePendingFocus()
    }

    override fun handleRefreshKey(): Boolean {
        val b = _binding ?: return false
        if (!isResumed || b.swipeRefresh.isRefreshing) return true
        b.swipeRefresh.isRefreshing = true
        loadWeekly()
        return true
    }

    private fun loadWeekly() {
        if (isLoading) return
        isLoading = true
        val token = ++requestToken
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val page = BiliApi.weeklySeries()
                if (token != requestToken) return@launch
                val title =
                    buildString {
                        append(page.current.subject)
                        page.current.label?.takeIf { it.isNotBlank() }?.let {
                            append(" · ")
                            append(it)
                        }
                    }
                binding.tvWeeklyTitle.text = title
                binding.tvWeeklyTitle.visibility = View.VISIBLE
                adapter.submit(page.items)
                _binding?.recycler?.postIfAlive(isAlive = { _binding != null && isResumed }) {
                    maybeConsumePendingFocus()
                    dpadGridController?.consumePendingFocusAfterLoadMore()
                }
                AppLog.i("Weekly", "load ok number=${page.current.number} items=${page.items.size}")
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.e("Weekly", "load failed", t)
                val message = (t as? BiliApiException)?.apiMessage?.takeIf { it.isNotBlank() }
                context?.let { AppToast.show(it, message ?: "每周必看加载失败，可查看 Logcat(标签 BLBL)") }
            } finally {
                if (token == requestToken) {
                    _binding?.swipeRefresh?.isRefreshing = false
                    isLoading = false
                }
            }
        }
    }

    private fun spanCountForWidth(): Int {
        val dm = resources.displayMetrics
        val widthDp = dm.widthPixels / dm.density
        return GridSpanPolicy.fixedSpanCountForWidthDp(
            widthDp = widthDp,
            overrideSpanCount = BiliClient.prefs.gridSpanCount,
        )
    }

    override fun requestFocusFirstCardFromTab(): Boolean {
        pendingFocusFromTab = true
        pendingFocusFromContentSwitch = false
        pendingFocusFromBackToTab0 = false
        return maybeConsumePendingFocus()
    }

    override fun requestFocusFirstCardFromContentSwitch(): Boolean {
        rememberFocusedPosition()
        pendingFocusFromContentSwitch = true
        pendingFocusFromTab = false
        pendingFocusFromBackToTab0 = false
        return maybeConsumePendingFocus()
    }

    override fun requestFocusFirstCardFromBackToTab0(): Boolean {
        pendingFocusFromBackToTab0 = true
        pendingFocusFromTab = false
        pendingFocusFromContentSwitch = false
        return maybeConsumePendingFocus()
    }

    private fun maybeConsumePendingFocus(): Boolean {
        if (!pendingFocusFromTab && !pendingFocusFromContentSwitch && !pendingFocusFromBackToTab0) return false
        if (!isAdded || _binding == null || !isResumed) return false
        if (!this::adapter.isInitialized) return false
        if (adapter.itemCount <= 0) {
            binding.recycler.requestFocus()
            clearPendingFocus()
            return true
        }
        val target =
            if (pendingFocusFromContentSwitch && !pendingFocusFromBackToTab0) {
                (lastFocusedAdapterPosition ?: 0).coerceIn(0, adapter.itemCount - 1)
            } else {
                0
            }
        val b = _binding ?: return false
        b.recycler.requestFocusAdapterPositionReliable(
            position = target,
            smoothScroll = false,
            isAlive = { _binding === b && isResumed },
            onFocused = {
                lastFocusedAdapterPosition = target
                clearPendingFocus()
            },
        )
        return true
    }

    private fun clearPendingFocus() {
        pendingFocusFromTab = false
        pendingFocusFromContentSwitch = false
        pendingFocusFromBackToTab0 = false
    }

    private fun rememberFocusedPosition() {
        val recycler = _binding?.recycler ?: return
        val focused = activity?.currentFocus ?: return
        if (!FocusTreeUtils.isDescendantOf(focused, recycler)) return
        val holder = recycler.findContainingViewHolder(focused) ?: return
        val position = holder.bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION } ?: return
        lastFocusedAdapterPosition = position
    }

    private fun focusSelectedTabIfAvailable(): Boolean {
        val parentView = parentFragment?.view ?: return false
        val tabLayout = parentView.findViewById<TabLayout>(R.id.tab_layout) ?: return false
        val tabStrip = tabLayout.getChildAt(0) as? ViewGroup ?: return false
        val position = tabLayout.selectedTabPosition.takeIf { it >= 0 } ?: 0
        return tabStrip.getChildAt(position)?.requestFocus() ?: false
    }

    private fun openDetail(position: Int) {
        requireContext().openVideoDetailFromPlaybackHandle(playbackHandle(), position)
    }

    private fun playbackHandle() = buildVideoCardPlaybackHandle(source = "Weekly", cardsProvider = adapter::snapshot)

    override fun onDestroyView() {
        requestToken++
        isLoading = false
        initialLoadTriggered = false
        dpadGridController?.release()
        dpadGridController = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        fun newInstance() = WeeklyFragment()
    }
}
