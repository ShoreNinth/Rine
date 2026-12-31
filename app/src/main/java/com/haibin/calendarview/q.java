package com.haibin.calendarview;

/**
 * 月份切换回调（原版 DetailCalendarActivity.java:365 setOnMonthChangeListener 的接口）。
 *
 * 该接口在反编译产物里是空接口，因为原版把回调实现内联进了 MonthViewPager；
 * 我方 vendored 库剥离了业务代码，这里恢复最小可用的回调签名。
 */
public interface q {
    void onMonthChange(int year, int month);
}
