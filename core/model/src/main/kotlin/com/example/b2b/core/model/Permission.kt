package com.example.b2b.core.model

/** Một dòng của `GET agent-account/me/permissions` — chỉ node lá có nghĩa (node nhóm luôn `canView=false`). */
data class Permission(
    val functionCode: String,
    val isLeaf: Boolean,
    val canView: Boolean,
    val canAdd: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val canChangePassword: Boolean,
)

enum class PermissionAction { VIEW, ADD, EDIT, DELETE, CHANGE_PASSWORD }

/** Quyền của phiên hiện tại. Chỉ sống trong bộ nhớ tiến trình (`ARCHITECTURE.md §6`). */
class PermissionSet(permissions: List<Permission>) {
    private val byCode: Map<String, Permission> = permissions.filter { it.isLeaf }.associateBy { it.functionCode }

    val codes: Set<String> get() = byCode.keys

    /** Code lá BE không trả về → false (fail-closed, khác web — DECISIONS 2026-09-29 pha I). */
    fun can(code: String, action: PermissionAction = PermissionAction.VIEW): Boolean {
        val p = byCode[code] ?: return false
        return when (action) {
            PermissionAction.VIEW -> p.canView
            PermissionAction.ADD -> p.canAdd
            PermissionAction.EDIT -> p.canEdit
            PermissionAction.DELETE -> p.canDelete
            PermissionAction.CHANGE_PASSWORD -> p.canChangePassword
        }
    }

    companion object {
        val EMPTY = PermissionSet(emptyList())
    }
}

data class Role(val code: String?, val name: String?)
