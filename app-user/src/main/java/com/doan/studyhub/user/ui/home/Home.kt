package com.doan.studyhub.user.ui.home

import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.doan.studyhub.core.data.PresenceSync
import com.doan.studyhub.core.data.model.Profile
import com.doan.studyhub.core.data.repository.AvatarRepository
import com.doan.studyhub.core.data.local.AvatarMode
import com.doan.studyhub.core.data.local.AvatarSelection
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.HomeBinding
import com.doan.studyhub.user.ui.auth.AuthViewModel
import com.doan.studyhub.user.ui.chat.Chat
import com.doan.studyhub.user.ui.chat.ChatDeepLink
import com.doan.studyhub.user.ui.feed.Feed
import com.doan.studyhub.user.ui.friend.Friend
import com.doan.studyhub.user.ui.group.Group
import com.doan.studyhub.user.ui.notification.Notification
import com.doan.studyhub.user.ui.notification.NotificationViewModel
import com.doan.studyhub.user.ui.post.Post
import com.doan.studyhub.user.ui.profile.EditProfileFragment
import com.doan.studyhub.user.ui.profile.AvatarImageLoader
import com.doan.studyhub.user.ui.profile.ProfileFragment
import com.doan.studyhub.user.ui.search.SearchFragment
import com.doan.studyhub.user.ui.settings.Settings
import com.doan.studyhub.user.ui.subject.Subject
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class Home : Fragment() {
    private var _binding: HomeBinding? = null
    private val binding get() = requireNotNull(_binding)
    private val auth: AuthViewModel by activityViewModels()
    private lateinit var avatars: AvatarRepository
    private var avatarRequest = 0
    // Single owner of notification state for every screen inside Home (badges + center).
    private val notifications: NotificationViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _binding = HomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        avatars = AvatarRepository(requireContext())
        PresenceSync.pingOnline()
        tintStatusBarArea()
        if (state == null) showRoot(Feed())
        setupListeners()
        observeState()
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.drawerLayout.closeDrawer(GravityCompat.START)
                } else if (childFragmentManager.backStackEntryCount > 0) {
                    closeDetail()
                } else {
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })
    }

    // The activity root pads the system bars, so the strip above the top bar is its background.
    private fun tintStatusBarArea() {
        val root = activityRoot() ?: return
        root.doOnLayout {
            if (_binding == null) return@doOnLayout
            val context = it.context
            root.background = LayerDrawable(
                arrayOf(
                    ColorDrawable(ContextCompat.getColor(context, R.color.background_light)),
                    ColorDrawable(ContextCompat.getColor(context, R.color.top_bar))
                )
            ).apply {
                setLayerGravity(1, Gravity.TOP)
                setLayerHeight(1, root.paddingTop)
            }
            setLightStatusBar(false)
        }
    }

    private fun resetStatusBarArea() {
        activityRoot()?.background = null
        setLightStatusBar(true)
    }

    private fun activityRoot(): View? =
        requireActivity().findViewById<ViewGroup>(android.R.id.content)?.getChildAt(0)

    private fun setLightStatusBar(light: Boolean) {
        val window = requireActivity().window
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = light
    }

    private fun showUnreadNotifications(count: Int) {
        val binding = _binding ?: return
        val hasUnread = count > 0
        binding.viewHamburgerBadge.isVisible = hasUnread
        binding.tvHeaderNotificationBadge.isVisible = hasUnread
        binding.tvNavNotificationBadge.isVisible = hasUnread

        val countText = if (count > 99) "99+" else count.toString()
        binding.tvHeaderNotificationBadge.text = countText
        binding.tvNavNotificationBadge.text = countText
        binding.tvNavNotificationBadge.contentDescription = getString(R.string.notification_unread_count, count)
        binding.tvHeaderNotificationBadge.contentDescription = getString(R.string.notification_unread_count, count)
    }

    fun openDetail(fragment: Fragment) {
        childFragmentManager.beginTransaction()
            .replace(R.id.containerMain, fragment)
            .addToBackStack("profile_detail")
            .commit()
        binding.drawerLayout.closeDrawer(GravityCompat.START)
    }

    // Opens search on top of the current screen; back returns to that screen.
    fun openSearch(query: String? = null, tab: com.doan.studyhub.core.data.model.SearchTab? = null) {
        val current = childFragmentManager.findFragmentById(R.id.containerMain)
        val fragment = SearchFragment.newInstance(query, tab)
        if (current is EditProfileFragment) current.requestLeave { openDetail(fragment) } else openDetail(fragment)
    }

    fun closeDetail() {
        val current = childFragmentManager.findFragmentById(R.id.containerMain)
        if (current is EditProfileFragment) current.requestLeave(::popDetail) else popDetail()
    }

    fun popDetail() { childFragmentManager.popBackStack() }

    fun closeGroupDetails() {
        childFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
    }

    fun onProfileUpdated(profile: Profile) { auth.updateProfileSnapshot(profile) }

    private fun requestRoot(fragment: Fragment) {
        val current = childFragmentManager.findFragmentById(R.id.containerMain)
        if (current is EditProfileFragment) current.requestLeave { showRoot(fragment) } else showRoot(fragment)
    }

    private fun showRoot(fragment: Fragment) {
        childFragmentManager.popBackStackImmediate(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        childFragmentManager.beginTransaction().replace(R.id.containerMain, fragment).commit()
        binding.drawerLayout.closeDrawer(GravityCompat.START)

        val tag = when (fragment) {
            is Feed -> "feed"
            is Subject -> "subject"
            is Post -> "post"
            is Group -> "group"
            is Friend -> "friend"
            is Chat -> "chat"
            is Notification -> "notification"
            is Settings -> "settings"
            else -> ""
        }
        updateDrawerSelection(tag)
    }

    private fun updateDrawerSelection(tag: String) {
        val binding = _binding ?: return
        val items = listOf(
            Triple(binding.btnNavFeed, binding.tvNavFeedText, "feed"),
            Triple(binding.btnNavSubject, binding.tvNavSubjectText, "subject"),
            Triple(binding.btnNavPost, binding.tvNavPostText, "post"),
            Triple(binding.btnNavGroup, binding.tvNavGroupText, "group"),
            Triple(binding.btnNavFriend, binding.tvNavFriendText, "friend"),
            Triple(binding.btnNavChat, binding.tvNavChatText, "chat"),
            Triple(binding.btnNavNotification, binding.tvNavNotificationText, "notification"),
            Triple(binding.btnNavSettings, binding.tvNavSettingsText, "settings")
        )
        items.forEach { (layout, textView, itemTag) ->
            val isSelected = itemTag == tag
            layout.isSelected = isSelected
            textView.setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun setupListeners() {
        binding.btnHamburger.setOnClickListener { binding.drawerLayout.openDrawer(GravityCompat.START) }
        binding.drawerLayout.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: View) = notifications.refresh()
        })

        // Logo Click: Navigate to Home/Feed (or scroll to top if already on Feed)
        binding.imgHeaderLogo.setOnClickListener {
            val current = childFragmentManager.findFragmentById(R.id.containerMain)
            if (current is Feed && childFragmentManager.backStackEntryCount == 0) {
                current.scrollToTop()
            } else {
                requestRoot(Feed())
            }
        }

        // Top Bar Quick Access Action Icons
        binding.btnHeaderSearch.setOnClickListener { openSearch() }
        binding.btnHeaderSubject.setOnClickListener { requestRoot(Subject()) }
        binding.btnHeaderFriend.setOnClickListener { requestRoot(Friend()) }
        binding.btnHeaderChat.setOnClickListener { requestRoot(Chat()) }
        binding.btnHeaderNotification.setOnClickListener { requestRoot(Notification()) }

        // Hamburger Navigation Drawer Items
        binding.layoutDrawerHeader.setOnClickListener { requestRoot(ProfileFragment()) }
        binding.btnNavFeed.setOnClickListener { requestRoot(Feed()) }
        binding.btnNavSubject.setOnClickListener { requestRoot(Subject()) }
        binding.btnNavPost.setOnClickListener { requestRoot(Post()) }
        binding.btnNavGroup.setOnClickListener { requestRoot(Group()) }
        binding.btnNavFriend.setOnClickListener { requestRoot(Friend()) }
        binding.btnNavChat.setOnClickListener { requestRoot(Chat()) }
        binding.btnNavNotification.setOnClickListener { requestRoot(Notification()) }
        binding.btnNavSettings.setOnClickListener { requestRoot(Settings()) }
        binding.btnDrawerSignOut.setOnClickListener {
            val action = {
                binding.drawerLayout.closeDrawer(GravityCompat.START)
                auth.signOut()
            }
            val current = childFragmentManager.findFragmentById(R.id.containerMain)
            if (current is EditProfileFragment) current.requestLeave(action) else action()
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    // A tapped message notification: open that conversation on top of the current screen.
                    ChatDeepLink.pending.collect { target ->
                        if (target != null) {
                            ChatDeepLink.consume(target)
                            openDetail(target.toFragment())
                        }
                    }
                }
                launch {
                    auth.uiState.collect { state ->
                        val profile = state.profile
                        binding.tvDrawerName.text = profile?.displayName?.ifBlank { "Học viên" } ?: "Người dùng"
                        binding.tvDrawerEmail.text = profile?.let { "@${it.username}" } ?: "Chưa cập nhật thông tin"
                        refreshAvatar(profile)
                        if (state.errorMessage != null && state.isAuthenticated) {
                            Toast.makeText(requireContext(), state.errorMessage, Toast.LENGTH_SHORT).show()
                            auth.clearMessages()
                        }
                        if (!state.isAuthenticated && !state.isCheckingSession && state.errorMessage == null &&
                            findNavController().currentDestination?.id == R.id.homeFragment) {
                            auth.clearMessages()
                            findNavController().navigate(R.id.action_main_to_signIn)
                        }
                    }
                }
                launch { avatars.revision.collect { refreshAvatar(auth.uiState.value.profile) } }
                // Foreground-only private channel; leaving STARTED closes it, re-entry re-subscribes and re-reads.
                launch { notifications.observeSignals() }
                launch {
                    notifications.uiState.map { it.unreadCount }.distinctUntilChanged().collect(::showUnreadNotifications)
                }
            }
        }
    }

    private fun refreshAvatar(profile: Profile?) {
        val request = ++avatarRequest
        AvatarImageLoader.show(this, binding.imgDrawerAvatar, AvatarSelection(AvatarMode.HIDDEN), null)
        if (profile == null) return
        viewLifecycleOwner.lifecycleScope.launch {
            val selection = avatars.selection(profile.id)
            if (_binding != null && request == avatarRequest && auth.uiState.value.profile?.id == profile.id) {
                AvatarImageLoader.show(this@Home, binding.imgDrawerAvatar, selection, profile.avatarUrl)
            }
        }
    }

    override fun onDestroyView() {
        resetStatusBarArea()
        _binding = null
        super.onDestroyView()
    }
}
