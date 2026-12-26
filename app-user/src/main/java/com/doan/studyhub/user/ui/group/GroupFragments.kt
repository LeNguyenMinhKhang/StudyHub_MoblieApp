package com.doan.studyhub.user.ui.group

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.doan.studyhub.core.data.model.GroupRole
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.*
import com.doan.studyhub.user.ui.chat.InitialsAvatarDrawable
import com.doan.studyhub.user.ui.home.Home
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch

private fun Fragment.home() = parentFragment as? Home
private fun Fragment.confirm(message: String, action: () -> Unit) {
    val lifecycle = viewLifecycleOwner.lifecycle
    val dialog = MaterialAlertDialogBuilder(requireContext())
        .setTitle(R.string.group_confirm).setMessage(message).setNegativeButton(R.string.group_cancel, null)
        .setPositiveButton(R.string.group_confirm) { _, _ ->
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) action()
        }.create()
    val observer = object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) { dialog.dismiss() }
    }
    lifecycle.addObserver(observer)
    dialog.setOnDismissListener { lifecycle.removeObserver(observer) }
    dialog.show()
}

private fun actionLabel(action: GroupAction) = when (action) {
    GroupAction.OPEN -> R.string.group_open
    GroupAction.ACCEPT -> R.string.group_accept
    GroupAction.DECLINE -> R.string.group_decline
    GroupAction.INVITE -> R.string.group_invite
    GroupAction.REVOKE -> R.string.group_revoke
    GroupAction.REMOVE -> R.string.group_remove
    GroupAction.TRANSFER -> R.string.group_transfer
}
private fun sectionLabel(section: GroupSection) = when (section) {
    GroupSection.GROUPS -> R.string.group_mine
    GroupSection.INCOMING -> R.string.group_incoming
    GroupSection.MEMBERS -> R.string.group_members
    GroupSection.PENDING -> R.string.group_pending
    GroupSection.FRIENDS -> R.string.group_friends
}

private fun sectionHint(section: GroupSection) = when (section) {
    GroupSection.GROUPS -> R.string.group_hint_groups
    GroupSection.INCOMING -> R.string.group_hint_incoming
    GroupSection.MEMBERS -> R.string.group_hint_members
    GroupSection.PENDING -> R.string.group_hint_pending
    GroupSection.FRIENDS -> R.string.group_hint_friends
}

private class GroupAdapter(private val click: (GroupRow, GroupAction) -> Unit) : RecyclerView.Adapter<GroupAdapter.Holder>() {
    private var section = GroupSection.GROUPS
    private var rows = emptyList<GroupRow>()
    private var busy: String? = null
    private var loading = false

    class Holder(val binding: ItemStudyGroupBinding) : RecyclerView.ViewHolder(binding.root)

    fun submit(state: GroupBrowseState) {
        section = state.section
        rows = state.rows
        busy = state.busy
        loading = state.loading
        notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemStudyGroupBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        with(holder.binding) {
            bindAvatar(row)
            title.text = row.title
            bindMeta(row)
            bindActions(row)
        }
    }

    private fun ItemStudyGroupBinding.bindAvatar(row: GroupRow) {
        val fallback = InitialsAvatarDrawable(row.title)
        val avatarUrl = row.avatarUrl?.takeIf { it.isNotBlank() }
        if (avatarUrl != null) {
            Glide.with(ivAvatar).load(avatarUrl).circleCrop().placeholder(fallback).error(fallback).into(ivAvatar)
        } else {
            Glide.with(ivAvatar).clear(ivAvatar)
            ivAvatar.setImageDrawable(fallback)
        }
    }

    private fun ItemStudyGroupBinding.bindMeta(row: GroupRow) {
        val context = root.context
        tvBadgePrimary.isVisible = false
        tvBadgeSecondary.isVisible = false
        subtitle.isVisible = false
        ivChevron.isVisible = section == GroupSection.GROUPS

        when (section) {
            GroupSection.GROUPS -> {
                if (!row.subjectName.isNullOrBlank()) {
                    tvBadgePrimary.isVisible = true
                    tvBadgePrimary.text = row.subjectName
                }
                val memberText = row.memberCount?.let { count ->
                    if (row.role == GroupRole.OWNER) {
                        context.getString(R.string.group_summary_no_subject, count, context.getString(R.string.group_owner))
                    } else {
                        context.getString(R.string.group_member_count, count)
                    }
                }
                if (memberText != null) {
                    tvBadgeSecondary.isVisible = true
                    tvBadgeSecondary.text = memberText
                    val isOwner = row.role == GroupRole.OWNER
                    tvBadgeSecondary.setBackgroundResource(if (isOwner) R.drawable.bg_streak_pill else R.drawable.bg_group_pill_neutral)
                    tvBadgeSecondary.setTextColor(ContextCompat.getColor(context, if (isOwner) R.color.on_accent else R.color.text_secondary))
                    (tvBadgeSecondary.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart =
                        if (tvBadgePrimary.isVisible) root.dp(6) else 0
                }
                val desc = row.description?.takeIf { it.isNotBlank() } ?: row.subtitle.takeIf { it.isNotBlank() && row.subjectName.isNullOrBlank() }
                if (desc != null) {
                    subtitle.isVisible = true
                    subtitle.text = desc
                }
            }
            GroupSection.INCOMING -> {
                if (!row.subjectName.isNullOrBlank()) {
                    tvBadgePrimary.isVisible = true
                    tvBadgePrimary.text = row.subjectName
                }
                val detailLines = listOfNotNull(
                    row.inviterName?.takeIf { it.isNotBlank() }?.let { context.getString(R.string.group_inviter, it) },
                    row.description?.takeIf { it.isNotBlank() }
                )
                val fallbackSubtitle = detailLines.ifEmpty { listOfNotNull(row.subtitle.takeIf { it.isNotBlank() }) }
                if (fallbackSubtitle.isNotEmpty()) {
                    subtitle.isVisible = true
                    subtitle.text = fallbackSubtitle.joinToString("\n")
                }
            }
            GroupSection.MEMBERS -> {
                val isOwner = row.role == GroupRole.OWNER || row.subtitle == GroupRole.OWNER.name
                tvBadgeSecondary.isVisible = true
                tvBadgeSecondary.setText(if (isOwner) R.string.group_owner else R.string.group_member)
                tvBadgeSecondary.setBackgroundResource(if (isOwner) R.drawable.bg_streak_pill else R.drawable.bg_group_pill_neutral)
                tvBadgeSecondary.setTextColor(ContextCompat.getColor(context, if (isOwner) R.color.on_accent else R.color.text_secondary))
                (tvBadgeSecondary.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = 0
            }
            GroupSection.PENDING -> {
                tvBadgeSecondary.isVisible = true
                tvBadgeSecondary.setText(R.string.group_pending_badge)
                tvBadgeSecondary.setBackgroundResource(R.drawable.bg_streak_pill)
                tvBadgeSecondary.setTextColor(ContextCompat.getColor(context, R.color.on_accent))
                (tvBadgeSecondary.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = 0
            }
            GroupSection.FRIENDS -> {
                val handle = row.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: row.subtitle.takeIf { it.isNotBlank() }
                if (handle != null) {
                    subtitle.isVisible = true
                    subtitle.text = handle
                }
            }
        }
        layoutBadges.isVisible = tvBadgePrimary.isVisible || tvBadgeSecondary.isVisible
    }

    private fun ItemStudyGroupBinding.bindActions(row: GroupRow) {
        val enabled = busy == null && !loading
        val canOpenCard = GroupAction.OPEN in row.actions && enabled
        root.isClickable = canOpenCard
        root.setOnClickListener(if (canOpenCard) View.OnClickListener { click(row, GroupAction.OPEN) } else null)

        // The whole card already opens the group, so it needs no separate "open" button.
        val rowActions = if (section == GroupSection.GROUPS) row.actions - GroupAction.OPEN else row.actions
        val hasActions = rowActions.isNotEmpty()
        dividerActions.isVisible = hasActions
        layoutActionsRow.isVisible = hasActions
        actions.removeAllViews()
        if (!hasActions) {
            tvActionHint.isVisible = false
            return
        }

        val hintRes = when (section) {
            GroupSection.GROUPS -> R.string.group_card_hint_open
            GroupSection.FRIENDS -> R.string.group_card_hint_invite
            GroupSection.PENDING -> R.string.group_card_hint_pending
            else -> null
        }
        tvActionHint.isVisible = hintRes != null
        hintRes?.let { tvActionHint.setText(it) }

        val fullWidthSplit = hintRes == null && rowActions.size > 1
        (actions.layoutParams as? LinearLayout.LayoutParams)?.apply {
            width = if (fullWidthSplit) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        }

        val orderedActions = when (section) {
            GroupSection.INCOMING -> listOfNotNull(
                GroupAction.DECLINE.takeIf { it in rowActions },
                GroupAction.ACCEPT.takeIf { it in rowActions }
            )
            GroupSection.MEMBERS -> listOfNotNull(
                GroupAction.TRANSFER.takeIf { it in rowActions },
                GroupAction.REMOVE.takeIf { it in rowActions }
            )
            else -> rowActions
        }

        orderedActions.forEachIndexed { index, action ->
            actions.addView(createActionButton(row, action, enabled, fullWidthSplit, index < orderedActions.lastIndex))
        }
    }

    private fun ItemStudyGroupBinding.createActionButton(
        row: GroupRow,
        action: GroupAction,
        enabled: Boolean,
        equalWeight: Boolean,
        hasTrailingSibling: Boolean
    ): MaterialButton {
        val context = root.context
        val isBusyRow = busy == row.id
        val isPrimary = action in setOf(GroupAction.OPEN, GroupAction.ACCEPT, GroupAction.INVITE)
        val isDanger = action in setOf(GroupAction.REMOVE, GroupAction.REVOKE)
        val bgColor = ContextCompat.getColor(context, if (isPrimary) R.color.primary else R.color.surface_light)
        val fgColor = ContextCompat.getColor(
            context,
            when {
                isPrimary -> R.color.on_primary
                isDanger -> R.color.error
                action == GroupAction.TRANSFER -> R.color.primary
                else -> R.color.text_secondary
            }
        )
        val strokeColor = ContextCompat.getColor(
            context,
            when {
                isDanger -> R.color.error
                action == GroupAction.TRANSFER -> R.color.primary
                else -> R.color.border_subtle
            }
        )
        val iconRes = when (action) {
            GroupAction.OPEN -> R.drawable.ic_arrow_forward
            GroupAction.ACCEPT -> R.drawable.ic_check_circle
            GroupAction.INVITE -> R.drawable.ic_person_add
            GroupAction.DECLINE, GroupAction.REVOKE -> R.drawable.ic_close
            GroupAction.REMOVE -> R.drawable.ic_delete
            GroupAction.TRANSFER -> R.drawable.ic_group
        }

        return MaterialButton(context).apply {
            setText(if (isBusyRow) R.string.group_saving else actionLabel(action))
            contentDescription = context.getString(R.string.group_action_for, context.getString(actionLabel(action)), row.title)
            isAllCaps = false
            textSize = if (equalWeight) 12.5f else 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            cornerRadius = root.dp(20)
            insetTop = 0
            insetBottom = 0
            minHeight = root.dp(40)
            minimumHeight = root.dp(40)
            minWidth = 0
            minimumWidth = 0
            val horizontalPad = root.dp(if (equalWeight) 10 else 14)
            setPadding(horizontalPad, 0, horizontalPad, 0)
            setTextColor(fgColor)
            backgroundTintList = ColorStateList.valueOf(bgColor)
            strokeWidth = if (isPrimary) 0 else root.dp(1)
            setStrokeColor(ColorStateList.valueOf(strokeColor))
            setIconResource(iconRes)
            iconTint = ColorStateList.valueOf(fgColor)
            iconSize = root.dp(16)
            iconPadding = root.dp(6)
            iconGravity = if (action == GroupAction.OPEN) MaterialButton.ICON_GRAVITY_TEXT_END else MaterialButton.ICON_GRAVITY_TEXT_START
            this.isEnabled = enabled
            alpha = if (enabled) 1f else 0.55f
            layoutParams = LinearLayout.LayoutParams(
                if (equalWeight) 0 else ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                if (equalWeight) 1f else 0f
            ).apply {
                if (hasTrailingSibling) marginEnd = root.dp(8)
            }
            setOnClickListener { click(row, action) }
        }
    }

    private fun View.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

abstract class GroupBrowserFragment : Fragment() {
    protected abstract val model: GroupBrowserViewModel
    private var binding: FragmentGroupBinding? = null
    private var choices = emptyList<GroupSection>()
    private var renderingTabs = false
    private val groupId get() = arguments?.getString("group_id")
    /** Members opens on MEMBERS; "Add member" opens on FRIENDS. */
    private val initialSection get() = arguments?.getString("section")
        ?.let { name -> GroupSection.values().firstOrNull { it.name == name } } ?: GroupSection.MEMBERS
    private var closing = false
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        closing = false
        return FragmentGroupBinding.inflate(inflater, container, false).also { binding = it }.root
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = requireNotNull(binding)
        val adapter = GroupAdapter { row, action ->
            val confirmText = when (action) {
                GroupAction.REMOVE -> getString(R.string.group_confirm_remove, row.title)
                GroupAction.TRANSFER -> getString(R.string.group_confirm_transfer, row.title)
                else -> null
            }
            if (confirmText == null) model.act(row, action) else confirm(confirmText) { model.act(row, action) }
        }
        b.rows.layoutManager = LinearLayoutManager(requireContext())
        b.rows.adapter = adapter
        b.btnBack.isVisible = groupId != null
        b.btnBack.setOnClickListener { home()?.closeDetail() }
        b.btnCreate.isVisible = groupId == null
        b.btnCreate.setOnClickListener { home()?.openDetail(CreateGroupFragment()) }
        b.btnEmptyAction.setOnClickListener { home()?.openDetail(CreateGroupFragment()) }
        b.refresh.setColorSchemeResources(R.color.primary)
        b.refresh.setOnRefreshListener { model.refresh() }
        b.btnRetry.setOnClickListener { model.refresh() }
        b.btnMore.setOnClickListener { model.more() }
        b.tabsSection.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (renderingTabs) return
                val target = tab.tag as? GroupSection ?: return
                if (model.state.value.section != target) model.show(target, groupId)
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        model.show(if (groupId == null) model.state.value.section else initialSection, groupId)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { state ->
                    val current = binding ?: return@collect
                    val options = if (groupId == null) listOf(GroupSection.GROUPS, GroupSection.INCOMING)
                        else if (state.detail?.role == GroupRole.OWNER) listOf(GroupSection.MEMBERS, GroupSection.PENDING, GroupSection.FRIENDS)
                        else listOf(GroupSection.MEMBERS, GroupSection.FRIENDS)
                    syncTabs(current.tabsSection, options, state.section)
                    current.tvTitle.text = state.detail?.name ?: getString(R.string.group_title)
                    current.tvHeaderSubtitle.setText(
                        if (groupId == null) R.string.group_header_subtitle else R.string.group_members_header_subtitle
                    )
                    current.tvSectionHint.setText(sectionHint(state.section))
                    current.refresh.isRefreshing = state.loading && state.rows.isNotEmpty()
                    current.layoutLoading.isVisible = state.loading && state.rows.isEmpty()

                    val errorMessage = state.actionError ?: state.error
                    current.layoutErrorBanner.isVisible = errorMessage != null
                    current.tvStatus.text = errorMessage.orEmpty()
                    current.btnRetry.isEnabled = !state.loading && state.busy == null

                    val isEmpty = !state.loading && state.loaded && state.rows.isEmpty() && state.error == null
                    renderEmptyState(current, isEmpty, state.section)

                    current.btnMore.isVisible = state.more
                    current.btnMore.isEnabled = !state.loading && state.busy == null
                    adapter.submit(state)
                    state.completedAction?.let {
                        model.acknowledged()
                        Toast.makeText(requireContext(), getString(R.string.group_action_done, getString(actionLabel(it))), Toast.LENGTH_SHORT).show()
                    }
                    state.openGroup?.let { id ->
                        model.opened()
                        home()?.openDetail(GroupChatFragment.newInstance(id))
                    }
                    if (state.inaccessible && !closing) {
                        closing = true
                        Toast.makeText(requireContext(), state.error ?: getString(R.string.group_closed), Toast.LENGTH_LONG).show()
                        home()?.closeGroupDetails()
                    }
                }
            }
        }
    }

    private fun syncTabs(tabs: TabLayout, options: List<GroupSection>, selected: GroupSection) {
        renderingTabs = true
        if (choices != options) {
            choices = options
            tabs.removeAllTabs()
            options.forEach { section ->
                tabs.addTab(tabs.newTab().setText(sectionLabel(section)).setTag(section), section == selected)
            }
        } else {
            val targetIndex = options.indexOf(selected)
            if (targetIndex >= 0 && tabs.selectedTabPosition != targetIndex) {
                tabs.getTabAt(targetIndex)?.select()
            }
        }
        renderingTabs = false
    }

    private fun renderEmptyState(b: FragmentGroupBinding, isEmpty: Boolean, section: GroupSection) {
        b.layoutEmptyState.isVisible = isEmpty
        if (!isEmpty) return
        val (icon, titleRes, descRes) = when (section) {
            GroupSection.GROUPS -> Triple(R.drawable.ic_group, R.string.group_empty_groups_title, R.string.group_empty_groups_desc)
            GroupSection.INCOMING -> Triple(R.drawable.ic_email, R.string.group_empty_incoming_title, R.string.group_empty_incoming_desc)
            GroupSection.MEMBERS -> Triple(R.drawable.ic_group, R.string.group_empty_members_title, R.string.group_empty_members_desc)
            GroupSection.PENDING -> Triple(R.drawable.ic_history, R.string.group_empty_pending_title, R.string.group_empty_pending_desc)
            GroupSection.FRIENDS -> Triple(R.drawable.ic_person_add, R.string.group_empty_friends_title, R.string.group_empty_friends_desc)
        }
        b.ivEmptyIcon.setImageResource(icon)
        b.tvEmptyTitle.setText(titleRes)
        b.tvEmptySubtitle.setText(descRes)
        b.btnEmptyAction.isVisible = groupId == null && section == GroupSection.GROUPS
    }

    override fun onResume() { super.onResume(); model.refresh() }
    override fun onDestroyView() {
        binding?.rows?.adapter = null
        binding?.tabsSection?.clearOnTabSelectedListeners()
        binding = null
        choices = emptyList()
        renderingTabs = false
        super.onDestroyView()
    }
}

class GroupMembersFragment : GroupBrowserFragment() {
    override val model: GroupMembersViewModel by viewModels()
    companion object {
        fun newInstance(id: String, section: GroupSection = GroupSection.MEMBERS) = GroupMembersFragment().apply {
            arguments = Bundle().apply { putString("group_id", id); putString("section", section.name) }
        }
    }
}

class CreateGroupFragment : Fragment() {
    private val model: CreateGroupViewModel by viewModels()
    private var binding: FragmentCreateGroupBinding? = null
    private var rendering = false
    private var subjectIds = emptyList<String>()
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        FragmentCreateGroupBinding.inflate(inflater, container, false).also { binding = it }.root
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = requireNotNull(binding)
        fun edit() {
            if (rendering) return
            val state = model.state.value
            val subject = if (state.loading || subjectIds.isEmpty() || (state.subjectId != null && state.subjectId !in subjectIds)) state.subjectId
                else subjectIds.getOrNull(b.subject.selectedItemPosition - 1)
            model.edit(b.name.text.toString(), b.description.text.toString(), subject)
        }
        b.name.doAfterTextChanged { edit() }; b.description.doAfterTextChanged { edit() }
        b.subject.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (!rendering && !model.state.value.loading && position == b.subject.selectedItemPosition) {
                    model.edit(b.name.text.toString(), b.description.text.toString(), subjectIds.getOrNull(position - 1))
                }
            }
        }
        b.btnBack.setOnClickListener { home()?.closeDetail() }
        b.btnSave.setOnClickListener { model.submit() }
        b.btnRetry.setOnClickListener { model.loadSubjects() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { state ->
                    val current = binding ?: return@collect
                    rendering = true
                    if (current.name.text.toString() != state.name) current.name.setText(state.name)
                    if (current.description.text.toString() != state.description) current.description.setText(state.description)
                    val activeIds = state.subjects.map { it.id }
                    val retainedSubject = state.subjectId?.takeIf { it !in activeIds }
                    val displayIds = activeIds + listOfNotNull(retainedSubject)
                    if (subjectIds != displayIds || current.subject.adapter == null) {
                        subjectIds = displayIds
                        current.subject.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item,
                            listOf(getString(R.string.group_no_subject)) + state.subjects.map { it.name } +
                                if (retainedSubject != null) listOf(getString(R.string.group_previous_subject)) else emptyList())
                    }
                    current.subject.setSelection(subjectIds.indexOf(state.subjectId) + 1)
                    current.name.isEnabled = !state.busy; current.description.isEnabled = !state.busy
                    current.subject.isEnabled = !state.busy && !state.loading
                    current.btnSave.isEnabled = !state.busy
                    current.btnRetry.isEnabled = !state.busy && !state.loading
                    current.status.text = state.error ?: when {
                        state.busy -> getString(R.string.group_saving)
                        state.loading -> getString(R.string.group_loading)
                        else -> ""
                    }
                    rendering = false
                    state.created?.let { id ->
                        model.createdOpened()
                        home()?.let { home -> home.closeDetail(); home.openDetail(GroupChatFragment.newInstance(id)) }
                    }
                }
            }
        }
        model.loadSubjects()
    }
    override fun onDestroyView() { binding?.subject?.onItemSelectedListener = null; binding = null; subjectIds = emptyList(); super.onDestroyView() }
}

/**
 * Group info, opened from the chat's info icon: avatar and summary on top, an owner-only edit form,
 * then icon rows (add member, members, documents, leave / archive). Subject is shown only when set.
 */
class GroupDetailFragment : Fragment() {
    private val model: GroupDetailViewModel by viewModels()
    private var binding: FragmentGroupDetailBinding? = null
    private var rendering = false
    private var closing = false
    private val id get() = requireNotNull(requireArguments().getString("group_id"))
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        closing = false
        return FragmentGroupDetailBinding.inflate(inflater, container, false).also { binding = it }.root
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = requireNotNull(binding)
        fun edit() {
            if (!rendering) model.edit(b.name.text.toString(), b.description.text.toString())
        }
        b.name.doAfterTextChanged { edit() }
        b.description.doAfterTextChanged { edit() }
        b.btnBack.setOnClickListener { home()?.closeDetail() }
        b.btnRetry.setOnClickListener { model.refresh() }
        b.btnAddMember.setOnClickListener { home()?.openDetail(GroupMembersFragment.newInstance(id, GroupSection.FRIENDS)) }
        b.btnMembers.setOnClickListener { home()?.openDetail(GroupMembersFragment.newInstance(id)) }
        b.btnDocuments.setOnClickListener {
            home()?.openDetail(com.doan.studyhub.user.ui.group.document.DocumentLibraryFragment.newInstance(id))
        }
        b.btnSave.setOnClickListener { model.save(b.name.text.toString(), b.description.text.toString()) }
        b.btnLeave.setOnClickListener { confirm(getString(R.string.group_confirm_leave, model.state.value.detail?.name.orEmpty())) { model.leave() } }
        b.btnArchive.setOnClickListener { confirm(getString(R.string.group_confirm_archive, model.state.value.detail?.name.orEmpty())) { model.archive() } }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { state ->
                    val current = binding ?: return@collect
                    val owner = state.detail?.role == GroupRole.OWNER
                    state.detail?.let { detail ->
                        current.title.text = detail.name
                        current.ivAvatar.setImageDrawable(InitialsAvatarDrawable(detail.name))
                        val role = getString(if (owner) R.string.group_owner else R.string.group_member)
                        current.summary.text = detail.subject?.let { getString(R.string.group_summary, it.name, detail.memberCount, role) }
                            ?: getString(R.string.group_summary_no_subject, detail.memberCount, role)
                        // Owners edit the description in the form below; others read it here.
                        current.tvDescription.text = detail.description.orEmpty()
                        current.tvDescription.isVisible = !owner && !detail.description.isNullOrBlank()
                    }
                    rendering = true
                    if (current.name.text.toString() != state.draftName) current.name.setText(state.draftName)
                    if (current.description.text.toString() != state.draftDescription) current.description.setText(state.draftDescription)
                    rendering = false
                    val ready = state.detail != null && !state.loading && !state.busy
                    current.layoutEdit.isVisible = owner
                    current.name.isEnabled = owner && ready; current.description.isEnabled = owner && ready
                    current.btnSave.isEnabled = ready
                    current.btnArchive.isVisible = owner
                    current.btnLeave.isVisible = state.detail != null && !owner
                    enable(current.btnArchive, ready); enable(current.btnLeave, ready)
                    enable(current.btnAddMember, ready); enable(current.btnMembers, ready)
                    enable(current.btnDocuments, state.detail != null)
                    current.btnRetry.isVisible = state.error != null
                    current.btnRetry.isEnabled = !state.loading && !state.busy
                    current.status.text = state.error ?: if (state.busy) getString(R.string.group_saving) else if (state.loading) getString(R.string.group_loading) else ""
                    if (state.saved) {
                        model.acknowledged()
                        Toast.makeText(requireContext(), R.string.group_saved, Toast.LENGTH_SHORT).show()
                    }
                    if (state.closed && !closing) {
                        closing = true
                        current.title.text = ""; current.summary.text = ""; current.name.setText(""); current.description.setText("")
                        Toast.makeText(requireContext(), state.error ?: getString(R.string.group_closed), Toast.LENGTH_LONG).show()
                        home()?.closeGroupDetails()
                    }
                }
            }
        }
        model.show(id)
    }

    private fun enable(row: View, enabled: Boolean) { row.isEnabled = enabled; row.alpha = if (enabled) 1f else 0.4f }

    override fun onResume() { super.onResume(); model.refresh() }
    override fun onDestroyView() { binding = null; rendering = false; super.onDestroyView() }
    companion object { fun newInstance(id: String) = GroupDetailFragment().apply { arguments = Bundle().apply { putString("group_id", id) } } }
}
