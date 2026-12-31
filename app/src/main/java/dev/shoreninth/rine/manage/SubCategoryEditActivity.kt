package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent

/**
 * 二级分类编辑入口：逻辑与 [CategoryEditActivity] 完全一致，只是固定为「二级分类」形态
 * （带所属一级分类选择、名称重名校验范围是本大类）。
 */
class SubCategoryEditActivity : CategoryEditActivity() {

    companion object {

        fun create(context: Context, subId: Long): Intent =
            Intent(context, SubCategoryEditActivity::class.java)
                .putExtra(CategoryEditActivity.EXTRA_SUB_ID, subId)

        fun createNew(context: Context, categoryId: Long, detailType: Int, bookId: Long = 0L): Intent =
            Intent(context, SubCategoryEditActivity::class.java)
                .putExtra(CategoryEditActivity.EXTRA_PARENT_ID, categoryId)
                .putExtra(CategoryEditActivity.EXTRA_DETAIL_TYPE, detailType)
                .putExtra(CategoryEditActivity.EXTRA_BOOK_ID, bookId)
    }
}
