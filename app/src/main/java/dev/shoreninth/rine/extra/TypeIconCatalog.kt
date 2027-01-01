package dev.shoreninth.rine.extra

/**
 * 分类图标全集：统一使用 Material Symbols Rounded（FILL=1）生成的 `ic_cat_*` 矢量资源。
 * 每项是 drawable 资源名，选择后作为分类 icon 字段保存，[dev.shoreninth.rine.core.util.CategoryIcon.of] 通过反射解析。
 */
object TypeIconCatalog {

    val ICON_DRAWABLES: List<String> = listOf(
        // 餐饮
        "ic_cat_meal", "ic_cat_toast", "ic_cat_dinner", "ic_cat_moon", "ic_cat_cafe",
        "ic_cat_fruit", "ic_cat_fastfood", "ic_cat_ramen", "ic_cat_coffee", "ic_cat_icecream",
        "ic_cat_wine",
        // 交通与出行
        "ic_cat_car", "ic_cat_train", "ic_cat_bus", "ic_cat_subway", "ic_cat_taxi",
        "ic_cat_gas", "ic_cat_ev", "ic_cat_parking", "ic_cat_cycle", "ic_cat_travel",
        "ic_cat_hotel", "ic_cat_archive",
        // 购物与消费
        "ic_cat_bag", "ic_cat_cart", "ic_cat_checkroom", "ic_cat_phone", "ic_cat_devices",
        "ic_cat_laptop", "ic_cat_headphones", "ic_cat_watch", "ic_cat_diamond", "ic_cat_camera",
        "ic_cat_gift", "ic_cat_store",
        // 居家与生活
        "ic_cat_home", "ic_cat_bolt", "ic_cat_water", "ic_cat_wifi", "ic_cat_cleaning",
        "ic_cat_build", "ic_cat_pets", "ic_cat_child", "ic_cat_heart", "ic_cat_spa",
        // 娱乐与学习
        "ic_cat_play", "ic_cat_movie", "ic_cat_music", "ic_cat_ticket", "ic_cat_fitness",
        "ic_cat_celebration", "ic_cat_learn", "ic_cat_book", "ic_cat_globe",
        // 医疗健康
        "ic_cat_med", "ic_cat_hospital", "ic_cat_pharmacy", "ic_cat_dentistry",
        // 财务与收入
        "ic_cat_pay", "ic_cat_bonus", "ic_cat_coin", "ic_cat_wallet", "ic_cat_card",
        "ic_cat_savings", "ic_cat_loan", "ic_cat_swap", "ic_cat_income", "ic_cat_expense",
        "ic_cat_stats", "ic_cat_pie", "ic_cat_receipt", "ic_cat_pass", "ic_cat_work",
        // 通用
        "ic_cat_edit", "ic_cat_tag", "ic_cat_star",
    )
}
