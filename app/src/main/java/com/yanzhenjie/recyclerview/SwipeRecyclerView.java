package com.yanzhenjie.recyclerview;


import dev.shoreninth.rine.R;
import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;
import com.yanzhenjie.recyclerview.touch.DefaultItemTouchHelper;
import com.yanzhenjie.recyclerview.widget.DefaultLoadMoreView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes2.dex */
public class SwipeRecyclerView extends RecyclerView {
    private static final int INVALID_POSITION = -1;
    public static final int LEFT_DIRECTION = 1;
    public static final int RIGHT_DIRECTION = -1;
    private boolean allowSwipeDelete;
    private boolean isAutoLoadMore;
    private boolean isLoadError;
    private boolean isLoadMore;
    private RecyclerView.AdapterDataObserver mAdapterDataObserver;
    private AdapterWrapper mAdapterWrapper;
    private boolean mDataEmpty;
    private List<Integer> mDisableSwipeItemMenuList;
    private int mDownX;
    private int mDownY;
    private List<View> mFooterViewList;
    private boolean mHasMore;
    private List<View> mHeaderViewList;
    private DefaultItemTouchHelper mItemTouchHelper;
    private n mLoadMoreListener;
    private o mLoadMoreView;
    protected SwipeMenuLayout mOldSwipedLayout;
    protected int mOldTouchedPosition;
    private e mOnItemClickListener;
    private f mOnItemLongClickListener;
    private g mOnItemMenuClickListener;
    protected int mScaleTouchSlop;
    private int mScrollState;
    private boolean mSwipeItemMenuEnable;
    private i mSwipeMenuCreator;

    public SwipeRecyclerView(Context context) {
        this(context, null);
    }

    private void checkAdapterExist(String str) {
        if (this.mAdapterWrapper != null) {
            throw new IllegalStateException(str);
        }
    }

    private void dispatchLoadMore() {
        if (this.isLoadError) {
            return;
        }
        if (!this.isAutoLoadMore) {
            o oVar = this.mLoadMoreView;
            if (oVar != null) {
                DefaultLoadMoreView defaultLoadMoreView = (DefaultLoadMoreView) oVar;
                defaultLoadMoreView.setVisibility(0);
                defaultLoadMoreView.a.setVisibility(8);
                TextView textView = defaultLoadMoreView.b;
                textView.setVisibility(0);
                textView.setText(R.string.x_recycler_click_load_more);
                return;
            }
            return;
        }
        if (this.isLoadMore || this.mDataEmpty || !this.mHasMore) {
            return;
        }
        this.isLoadMore = true;
        o oVar2 = this.mLoadMoreView;
        if (oVar2 != null) {
            DefaultLoadMoreView defaultLoadMoreView2 = (DefaultLoadMoreView) oVar2;
            defaultLoadMoreView2.setVisibility(0);
            defaultLoadMoreView2.a.setVisibility(0);
            TextView textView2 = defaultLoadMoreView2.b;
            textView2.setVisibility(0);
            textView2.setText(R.string.x_recycler_load_more_message);
        }
    }

    private View getSwipeMenuView(View view) {
        if (view instanceof SwipeMenuLayout) {
            return view;
        }
        ArrayList arrayList = new ArrayList();
        arrayList.add(view);
        while (!arrayList.isEmpty()) {
            View view2 = (View) arrayList.remove(0);
            if (view2 instanceof ViewGroup) {
                if (view2 instanceof SwipeMenuLayout) {
                    return view2;
                }
                ViewGroup viewGroup = (ViewGroup) view2;
                int childCount = viewGroup.getChildCount();
                for (int i10 = 0; i10 < childCount; i10++) {
                    arrayList.add(viewGroup.getChildAt(i10));
                }
            }
        }
        return view;
    }

    private boolean handleUnDown(int i10, int i11, boolean z4) {
        int i12 = this.mDownX - i10;
        int i13 = this.mDownY - i11;
        if (Math.abs(i12) > this.mScaleTouchSlop && Math.abs(i12) > Math.abs(i13)) {
            return false;
        }
        if (Math.abs(i13) >= this.mScaleTouchSlop || Math.abs(i12) >= this.mScaleTouchSlop) {
            return z4;
        }
        return false;
    }

    private void initializeItemTouchHelper() {
        if (this.mItemTouchHelper == null) {
            DefaultItemTouchHelper defaultItemTouchHelper = new DefaultItemTouchHelper();
            this.mItemTouchHelper = defaultItemTouchHelper;
            defaultItemTouchHelper.attachToRecyclerView(this);
        }
    }

    public void addFooterView(View view) {
        this.mFooterViewList.add(view);
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper != null) {
            adapterWrapper.addFooterViewAndNotify(view);
        }
    }

    public void addHeaderView(View view) {
        this.mHeaderViewList.add(view);
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper != null) {
            adapterWrapper.addHeaderViewAndNotify(view);
        }
    }

    public int getFooterCount() {
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper == null) {
            return 0;
        }
        return adapterWrapper.getFooterCount();
    }

    public int getHeaderCount() {
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper == null) {
            return 0;
        }
        return adapterWrapper.getHeaderCount();
    }

    public int getItemViewType(int i10) {
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper == null) {
            return 0;
        }
        return adapterWrapper.getItemViewType(i10);
    }

    public RecyclerView.Adapter getOriginAdapter() {
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper == null) {
            return null;
        }
        return adapterWrapper.getOriginAdapter();
    }

    public int getPosition(int i10) {
        return i10 - getHeaderCount();
    }

    public boolean isItemViewSwipeEnabled() {
        initializeItemTouchHelper();
        return this.mItemTouchHelper.isItemViewSwipeEnabled();
    }

    public boolean isLongPressDragEnabled() {
        initializeItemTouchHelper();
        return this.mItemTouchHelper.isLongPressDragEnabled();
    }

    public boolean isSwipeItemMenuEnabled() {
        return this.mSwipeItemMenuEnable;
    }

    public void loadMoreError(int i10, String str) {
        this.isLoadMore = false;
        this.isLoadError = true;
        o oVar = this.mLoadMoreView;
        if (oVar != null) {
            DefaultLoadMoreView defaultLoadMoreView = (DefaultLoadMoreView) oVar;
            defaultLoadMoreView.setVisibility(0);
            defaultLoadMoreView.a.setVisibility(8);
            TextView textView = defaultLoadMoreView.b;
            textView.setVisibility(0);
            if (TextUtils.isEmpty(str)) {
                str = defaultLoadMoreView.getContext().getString(R.string.x_recycler_load_error);
            }
            textView.setText(str);
        }
    }

    public final void loadMoreFinish(boolean z4, boolean z7) {
        this.isLoadMore = false;
        this.isLoadError = false;
        this.mDataEmpty = z4;
        this.mHasMore = z7;
        o oVar = this.mLoadMoreView;
        if (oVar != null) {
            DefaultLoadMoreView defaultLoadMoreView = (DefaultLoadMoreView) oVar;
            if (z7) {
                defaultLoadMoreView.setVisibility(4);
                return;
            }
            defaultLoadMoreView.setVisibility(0);
            ProgressBar progressBar = defaultLoadMoreView.a;
            TextView textView = defaultLoadMoreView.b;
            if (z4) {
                progressBar.setVisibility(8);
                textView.setVisibility(0);
                textView.setText(R.string.x_recycler_data_empty);
            } else {
                progressBar.setVisibility(8);
                textView.setVisibility(0);
                textView.setText(R.string.x_recycler_more_not);
            }
        }
    }

    public boolean onInterceptTouchEvent(MotionEvent motionEvent) {
        return super.onInterceptTouchEvent(motionEvent);
    }

    public void onScrollStateChanged(int i10) {
        this.mScrollState = i10;
    }

    public void onScrolled(int i10, int i11) {
        RecyclerView.LayoutManager layoutManager = getLayoutManager();
        if (layoutManager instanceof LinearLayoutManager) {
            LinearLayoutManager linearLayoutManager = (LinearLayoutManager) layoutManager;
            int itemCount = linearLayoutManager.getItemCount();
            if (itemCount > 0 && itemCount == linearLayoutManager.findLastVisibleItemPosition() + 1) {
                int i12 = this.mScrollState;
                if (i12 == 1 || i12 == 2) {
                    dispatchLoadMore();
                    return;
                }
                return;
            }
            return;
        }
        if (layoutManager instanceof StaggeredGridLayoutManager) {
            StaggeredGridLayoutManager staggeredGridLayoutManager = (StaggeredGridLayoutManager) layoutManager;
            int itemCount2 = staggeredGridLayoutManager.getItemCount();
            if (itemCount2 <= 0) {
                return;
            }
            int[] iArrFindLastCompletelyVisibleItemPositions = staggeredGridLayoutManager.findLastCompletelyVisibleItemPositions((int[]) null);
            if (itemCount2 == iArrFindLastCompletelyVisibleItemPositions[iArrFindLastCompletelyVisibleItemPositions.length - 1] + 1) {
                int i13 = this.mScrollState;
                if (i13 == 1 || i13 == 2) {
                    dispatchLoadMore();
                }
            }
        }
    }

    public boolean onTouchEvent(MotionEvent motionEvent) {
        SwipeMenuLayout swipeMenuLayout;
        if (motionEvent.getAction() == 2 && (swipeMenuLayout = this.mOldSwipedLayout) != null && swipeMenuLayout.a()) {
            this.mOldSwipedLayout.c();
        }
        return super.onTouchEvent(motionEvent);
    }

    public void removeFooterView(View view) {
        this.mFooterViewList.remove(view);
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper != null) {
            adapterWrapper.removeFooterViewAndNotify(view);
        }
    }

    public void removeHeaderView(View view) {
        this.mHeaderViewList.remove(view);
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper != null) {
            adapterWrapper.removeHeaderViewAndNotify(view);
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void setAdapter(RecyclerView.Adapter adapter) {
        AdapterWrapper adapterWrapper = this.mAdapterWrapper;
        if (adapterWrapper != null) {
            adapterWrapper.getOriginAdapter().unregisterAdapterDataObserver(this.mAdapterDataObserver);
        }
        if (adapter == null) {
            this.mAdapterWrapper = null;
        } else {
            adapter.registerAdapterDataObserver(this.mAdapterDataObserver);
            AdapterWrapper adapterWrapper2 = new AdapterWrapper(getContext(), adapter);
            this.mAdapterWrapper = adapterWrapper2;
            adapterWrapper2.setOnItemClickListener(this.mOnItemClickListener);
            this.mAdapterWrapper.setOnItemLongClickListener(this.mOnItemLongClickListener);
            this.mAdapterWrapper.setSwipeMenuCreator(null);
            this.mAdapterWrapper.setOnItemMenuClickListener(this.mOnItemMenuClickListener);
            if (this.mHeaderViewList.size() > 0) {
                Iterator<View> it = this.mHeaderViewList.iterator();
                while (it.hasNext()) {
                    this.mAdapterWrapper.addHeaderView(it.next());
                }
            }
            if (this.mFooterViewList.size() > 0) {
                Iterator<View> it2 = this.mFooterViewList.iterator();
                while (it2.hasNext()) {
                    this.mAdapterWrapper.addFooterView(it2.next());
                }
            }
        }
        super.setAdapter(this.mAdapterWrapper);
    }

    public void setAutoLoadMore(boolean z4) {
        this.isAutoLoadMore = z4;
    }

    public void setItemDragListener(com.yanzhenjie.recyclerview.touch.a aVar) {
        if (aVar != null) {
            setOnItemMoveListener(new l(aVar));
            setOnItemStateChangedListener(new m(aVar));
        }
    }

    public void setItemViewSwipeEnabled(boolean z4) {
        initializeItemTouchHelper();
        this.allowSwipeDelete = z4;
        this.mItemTouchHelper.setItemViewSwipeEnabled(z4);
    }

    public void setLayoutManager(RecyclerView.LayoutManager layoutManager) {
        if (layoutManager instanceof GridLayoutManager) {
            final GridLayoutManager gridLayoutManager = (GridLayoutManager) layoutManager;
            final GridLayoutManager.SpanSizeLookup spanSizeLookup = gridLayoutManager.getSpanSizeLookup();
            gridLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() { // from class: com.yanzhenjie.recyclerview.SwipeRecyclerView.5
                public int getSpanSize(int i10) {
                    if (SwipeRecyclerView.this.mAdapterWrapper.isHeader(i10) || SwipeRecyclerView.this.mAdapterWrapper.isFooter(i10)) {
                        return gridLayoutManager.getSpanCount();
                    }
                    GridLayoutManager.SpanSizeLookup spanSizeLookup2 = spanSizeLookup;
                    if (spanSizeLookup2 != null) {
                        return spanSizeLookup2.getSpanSize(i10 - SwipeRecyclerView.this.getHeaderCount());
                    }
                    return 1;
                }
            });
        }
        super.setLayoutManager(layoutManager);
    }

    public void setLoadMoreListener(n nVar) {
    }

    public void setLoadMoreView(o oVar) {
        this.mLoadMoreView = oVar;
    }

    public void setLongPressDragEnabled(boolean z4) {
        setLongPressDragEnabled(z4, null);
    }

    public void setOnItemClickListener(e eVar) {
        if (eVar == null) {
            return;
        }
        checkAdapterExist("Cannot set item click listener, setAdapter has already been called.");
        this.mOnItemClickListener = eVar;
    }

    public void setOnItemLongClickListener(f fVar) {
        if (fVar == null) {
            return;
        }
        checkAdapterExist("Cannot set item long click listener, setAdapter has already been called.");
        this.mOnItemLongClickListener = fVar;
    }

    public void setOnItemMenuClickListener(g gVar) {
        if (gVar == null) {
            return;
        }
        checkAdapterExist("Cannot set menu item click listener, setAdapter has already been called.");
        this.mOnItemMenuClickListener = gVar;
    }

    public void setOnItemMoveListener(com.yanzhenjie.recyclerview.touch.b bVar) {
        initializeItemTouchHelper();
        this.mItemTouchHelper.setOnItemMoveListener(bVar);
    }

    public void setOnItemMovementListener(com.yanzhenjie.recyclerview.touch.c cVar) {
        initializeItemTouchHelper();
        this.mItemTouchHelper.setOnItemMovementListener(cVar);
    }

    public void setOnItemStateChangedListener(com.yanzhenjie.recyclerview.touch.d dVar) {
        initializeItemTouchHelper();
        this.mItemTouchHelper.setOnItemStateChangedListener(dVar);
    }

    public void setSwipeItemMenuEnabled(boolean z4) {
        this.mSwipeItemMenuEnable = z4;
    }

    public void setSwipeMenuCreator(i iVar) {
        if (iVar == null) {
            return;
        }
        checkAdapterExist("Cannot set menu creator, setAdapter has already been called.");
    }

    public void smoothCloseMenu() {
        SwipeMenuLayout swipeMenuLayout = this.mOldSwipedLayout;
        if (swipeMenuLayout == null || !swipeMenuLayout.a()) {
            return;
        }
        this.mOldSwipedLayout.c();
    }

    public void smoothOpenLeftMenu(int i10) {
        smoothOpenMenu(i10, 1, 200);
    }

    public void smoothOpenMenu(int i10, int i11, int i12) {
        SwipeMenuLayout swipeMenuLayout = this.mOldSwipedLayout;
        if (swipeMenuLayout != null && swipeMenuLayout.a()) {
            this.mOldSwipedLayout.c();
        }
        int headerCount = getHeaderCount() + i10;
        RecyclerView.ViewHolder viewHolderFindViewHolderForAdapterPosition = findViewHolderForAdapterPosition(headerCount);
        if (viewHolderFindViewHolderForAdapterPosition != null) {
            View swipeMenuView = getSwipeMenuView(viewHolderFindViewHolderForAdapterPosition.itemView);
            if (swipeMenuView instanceof SwipeMenuLayout) {
                SwipeMenuLayout swipeMenuLayout2 = (SwipeMenuLayout) swipeMenuView;
                this.mOldSwipedLayout = swipeMenuLayout2;
                if (i11 == -1) {
                    this.mOldTouchedPosition = headerCount;
                    h hVar = swipeMenuLayout2.m;
                    if (hVar != null) {
                        swipeMenuLayout2.n = hVar;
                        swipeMenuLayout2.d(i12);
                        return;
                    }
                    return;
                }
                if (i11 == 1) {
                    this.mOldTouchedPosition = headerCount;
                    d dVar = swipeMenuLayout2.l;
                    if (dVar != null) {
                        swipeMenuLayout2.n = dVar;
                        swipeMenuLayout2.d(i12);
                    }
                }
            }
        }
    }

    public void smoothOpenRightMenu(int i10) {
        smoothOpenMenu(i10, -1, 200);
    }

    public void startDrag(RecyclerView.ViewHolder viewHolder) {
        initializeItemTouchHelper();
        this.mItemTouchHelper.startDrag(viewHolder);
    }

    public void startSwipe(RecyclerView.ViewHolder viewHolder) {
        initializeItemTouchHelper();
        this.mItemTouchHelper.startSwipe(viewHolder);
    }

    /* JADX WARN: Multi-variable type inference failed */
    public void useDefaultLoadMore() {
        DefaultLoadMoreView defaultLoadMoreView = new DefaultLoadMoreView(getContext(), null);
        addFooterView(defaultLoadMoreView);
        setLoadMoreView(defaultLoadMoreView);
    }

    public SwipeRecyclerView(Context context, AttributeSet attributeSet) {
        this(context, attributeSet, 0);
    }

    public boolean isSwipeItemMenuEnabled(int i10) {
        return !this.mDisableSwipeItemMenuList.contains(Integer.valueOf(i10));
    }

    public void setLongPressDragEnabled(boolean z4, com.yanzhenjie.recyclerview.touch.a aVar) {
        initializeItemTouchHelper();
        this.mItemTouchHelper.setLongPressDragEnabled(z4);
        if (aVar != null) {
            setOnItemMoveListener(new j(aVar));
            setOnItemStateChangedListener(new k(aVar));
        }
    }

    public void setSwipeItemMenuEnabled(int i10, boolean z4) {
        if (z4) {
            if (this.mDisableSwipeItemMenuList.contains(Integer.valueOf(i10))) {
                this.mDisableSwipeItemMenuList.remove(Integer.valueOf(i10));
            }
        } else {
            if (this.mDisableSwipeItemMenuList.contains(Integer.valueOf(i10))) {
                return;
            }
            this.mDisableSwipeItemMenuList.add(Integer.valueOf(i10));
        }
    }

    public void smoothOpenLeftMenu(int i10, int i11) {
        smoothOpenMenu(i10, 1, i11);
    }

    public void smoothOpenRightMenu(int i10, int i11) {
        smoothOpenMenu(i10, -1, i11);
    }

    /* JADX WARN: Multi-variable type inference failed */
    public SwipeRecyclerView(Context context, AttributeSet attributeSet, int i10) {
        super(context, attributeSet, i10);
        this.mOldTouchedPosition = -1;
        this.mSwipeItemMenuEnable = true;
        this.mDisableSwipeItemMenuList = new ArrayList();
        this.mAdapterDataObserver = new RecyclerView.AdapterDataObserver() { // from class: com.yanzhenjie.recyclerview.SwipeRecyclerView.6
            public void onChanged() {
                SwipeRecyclerView.this.mAdapterWrapper.notifyDataSetChanged();
            }

            public void onItemRangeChanged(int i11, int i12) {
                SwipeRecyclerView.this.mAdapterWrapper.notifyItemRangeChanged(SwipeRecyclerView.this.getHeaderCount() + i11, i12);
            }

            public void onItemRangeInserted(int i11, int i12) {
                SwipeRecyclerView.this.mAdapterWrapper.notifyItemRangeInserted(SwipeRecyclerView.this.getHeaderCount() + i11, i12);
            }

            public void onItemRangeMoved(int i11, int i12, int i13) {
                SwipeRecyclerView.this.mAdapterWrapper.notifyItemMoved(SwipeRecyclerView.this.getHeaderCount() + i11, SwipeRecyclerView.this.getHeaderCount() + i12);
            }

            public void onItemRangeRemoved(int i11, int i12) {
                SwipeRecyclerView.this.mAdapterWrapper.notifyItemRangeRemoved(SwipeRecyclerView.this.getHeaderCount() + i11, i12);
            }

            public void onItemRangeChanged(int i11, int i12, Object obj) {
                SwipeRecyclerView.this.mAdapterWrapper.notifyItemRangeChanged(SwipeRecyclerView.this.getHeaderCount() + i11, i12, obj);
            }
        };
        this.mHeaderViewList = new ArrayList();
        this.mFooterViewList = new ArrayList();
        this.mScrollState = -1;
        this.isLoadMore = false;
        this.isAutoLoadMore = true;
        this.isLoadError = false;
        this.mDataEmpty = true;
        this.mHasMore = false;
        this.mScaleTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    }
}
