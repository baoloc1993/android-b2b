package com.example.b2b.feature.accountadmin.domain

import kotlinx.serialization.Serializable
import com.example.b2b.feature.accountadmin.data.FunctionDto
import com.example.b2b.feature.accountadmin.data.MatrixCellBody
import com.example.b2b.feature.accountadmin.data.MatrixFunctionDto
import com.example.b2b.feature.accountadmin.data.RoleGroupDto

/** Nháp tấm S58. */
@Serializable
data class GroupDraft(val code: String = "", val name: String = "", val description: String = "", val isActive: Boolean = true)

data class GroupErrors(val code: String? = null, val name: String? = null) {
    val isEmpty: Boolean get() = code == null && name == null
}

/** Nhóm quyền S57 / S58 (AC-5). */
object GroupRules {
    const val MAX_CODE = 6
    const val DUPLICATE_CODE = "Mã nhóm đã tồn tại."
    const val CODE_TOO_LONG = "Mã nhóm tối đa 6 ký tự"
    const val SYSTEM_LOCKED = "Nhóm hệ thống không thể chỉnh sửa."

    /** Mã tự viết hoa, bỏ khoảng trắng, cắt 6 ký tự. */
    /** Chỉ A–Z, 0–9 (dogfood breaker vòng 6: mã có dấu lưu thành byte vỡ, nhóm không xoá được). */
    fun codeInput(raw: String): String = raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(MAX_CODE)

    fun validate(d: GroupDraft): GroupErrors = GroupErrors(
        code = when {
            d.code.isBlank() -> "Vui lòng nhập Mã nhóm."
            d.code.length > MAX_CODE -> CODE_TOO_LONG
            else -> null
        },
        name = "Vui lòng nhập Tên nhóm.".takeIf { d.name.isBlank() },
    )

    fun draftOf(g: RoleGroupDto) = GroupDraft(g.code, g.name.orEmpty(), g.description.orEmpty(), g.isActive)

    fun label(g: RoleGroupDto): String = g.name?.takeIf { it.isNotBlank() } ?: g.code
}

/** Một ô ma trận của một lá. */
@Serializable
data class Cell(
    val view: Boolean = false,
    val add: Boolean = false,
    val edit: Boolean = false,
    val delete: Boolean = false,
    val changePassword: Boolean = false,
)

enum class MatrixColumn(val label: String) { VIEW("Xem"), ADD("Thêm"), EDIT("Sửa"), DELETE("Xóa"), CHANGE_PASSWORD("Đổi MK") }

fun Cell.get(c: MatrixColumn): Boolean = when (c) {
    MatrixColumn.VIEW -> view
    MatrixColumn.ADD -> add
    MatrixColumn.EDIT -> edit
    MatrixColumn.DELETE -> delete
    MatrixColumn.CHANGE_PASSWORD -> changePassword
}

fun Cell.set(c: MatrixColumn, v: Boolean): Cell = when (c) {
    MatrixColumn.VIEW -> copy(view = v)
    MatrixColumn.ADD -> copy(add = v)
    MatrixColumn.EDIT -> copy(edit = v)
    MatrixColumn.DELETE -> copy(delete = v)
    MatrixColumn.CHANGE_PASSWORD -> copy(changePassword = v)
}

/** Một hàng đã trải phẳng của cây C26: [leaf] = có ô; [depth] = cấp thụt lề. */
data class TreeRow(
    val code: String,
    val name: String,
    val depth: Int,
    val leaf: Boolean,
    val supportsChangePassword: Boolean,
    val parentCode: String?,
    val hasChildren: Boolean,
)

/** Ma trận phân quyền S59 (AC-6) — cây chức năng + thao tác ô. */
object MatrixRules {
    val SELECT_ALL_COLUMNS = listOf(MatrixColumn.VIEW, MatrixColumn.ADD, MatrixColumn.EDIT, MatrixColumn.DELETE)

    /**
     * Cây từ `permissions/functions`: sắp `sortOrder` trong từng cấp (BE hai SP thứ tự khác nhau); node có cha không tồn tại
     * → gắn gốc; hàng cha = `!isLeaf` hoặc có con (không có ô). Trả danh sách trải phẳng theo thứ tự duyệt sâu.
     */
    fun tree(functions: List<FunctionDto>): List<TreeRow> {
        val byCode = functions.associateBy { it.code }
        val children = functions.groupBy { f -> f.parentCode?.takeIf { it.isNotBlank() && it != f.code && it in byCode } }
        val out = mutableListOf<TreeRow>()
        val seen = mutableSetOf<String>()
        fun walk(parent: String?, depth: Int) {
            children[parent].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.code })).forEach { f ->
                if (!seen.add(f.code)) return@forEach
                val kids = children[f.code].orEmpty().isNotEmpty()
                out += TreeRow(
                    f.code, f.name?.takeIf { it.isNotBlank() } ?: f.code, depth,
                    f.isLeaf && !kids, f.supportsChangePassword, parent, kids
                )
                walk(f.code, depth + 1)
            }
        }
        walk(null, 0)
        // Vòng cha–con (dữ liệu hỏng) → node chưa duyệt gắn gốc, không mất hàng.
        functions.filter { it.code !in seen }.sortedBy { it.sortOrder }.forEach { f ->
            seen += f.code
            out += TreeRow(f.code, f.name ?: f.code, 0, f.isLeaf, f.supportsChangePassword, null, false)
        }
        return out
    }

    /** `permissions/{roleCode}` → ô của mọi lá (Đổi MK chỉ khi hỗ trợ). */
    fun cells(rows: List<TreeRow>, matrix: List<MatrixFunctionDto>): Map<String, Cell> {
        val byCode = matrix.associateBy { it.functionCode }
        return rows.filter { it.leaf }.associate { r ->
            val m = byCode[r.code]
            r.code to Cell(
                view = m?.canView == true,
                add = m?.canAdd == true,
                edit = m?.canEdit == true,
                delete = m?.canDelete == true,
                changePassword = r.supportsChangePassword && m?.canChangePassword == true,
            )
        }
    }

    /** Hàng hiển thị khi một số nhánh thu gọn: ẩn mọi hậu duệ của node trong [collapsed]. */
    fun visible(rows: List<TreeRow>, collapsed: Set<String>): List<TreeRow> {
        val hiddenUnder = mutableSetOf<String>()
        return rows.filter { r ->
            val hidden = r.parentCode != null && (r.parentCode in collapsed || r.parentCode in hiddenUnder)
            if (hidden) hiddenUnder += r.code
            !hidden
        }
    }

    fun allChecked(cells: Map<String, Cell>, column: MatrixColumn): Boolean = cells.isNotEmpty() && cells.values.all { it.get(column) }

    /** "Chọn tất cả": áp một cột lên mọi lá — tick khi chưa đủ, bỏ khi đã đủ. */
    fun toggleAll(cells: Map<String, Cell>, column: MatrixColumn): Map<String, Cell> {
        val v = !allChecked(cells, column)
        return cells.mapValues { it.value.set(column, v) }
    }

    fun toggle(cells: Map<String, Cell>, code: String, column: MatrixColumn, supportsChangePassword: Boolean): Map<String, Cell> {
        if (column == MatrixColumn.CHANGE_PASSWORD && !supportsChangePassword) return cells
        val c = cells[code] ?: return cells
        return cells + (code to c.set(column, !c.get(column)))
    }

    /** Body `PUT permissions/{roleCode}` — **chỉ lá**, đủ 5 cột. */
    fun body(cells: Map<String, Cell>): List<MatrixCellBody> = cells.toSortedMap().map { (code, c) ->
        MatrixCellBody(code, c.view, c.add, c.edit, c.delete, c.changePassword)
    }
}
