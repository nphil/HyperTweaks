/*
 * This file is part of HyperCeiler.

 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.

 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.

 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.sevtinge.hyperceiler.R;

import com.sevtinge.hyperceiler.common.ui.HtHeaderLayout;

public class ListContainerView extends FrameLayout {

    private ViewGroup mContentView;
    private View mHeaderView;
    private HtHeaderLayout mNestedHeader;
    private ViewGroup mPrefsContainer;
    private NestedScrollView mNestedScrollView;
    private ViewGroup mContainerView;
    private RecyclerView mRecyclerView;

    public ListContainerView(@NonNull Context context) {
        this(context, null);
    }

    public ListContainerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ListContainerView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initListView();
    }

    private void initListView() {
        View.inflate(getContext(), R.layout.view_list_container, this);
        mContentView = findViewById(R.id.content);
        mNestedHeader = findViewById(R.id.nested_header_layout);
        mNestedScrollView = findViewById(R.id.scrollview);
        mContainerView = findViewById(R.id.container);
        mPrefsContainer = findViewById(R.id.prefs_container);
        mRecyclerView = findViewById(android.R.id.list);
        mHeaderView = findViewById(R.id.search_bar);

        mHeaderView.setVisibility(View.GONE);
        mRecyclerView.setVisibility(View.GONE);
    }

    public ViewGroup getContentView() {
        return mContentView;
    }

    public ViewGroup getContainerView() {
        return mContainerView;
    }

    public HtHeaderLayout getNestedHeader() {
        return mNestedHeader;
    }

    public View getHeaderView() {
        return mHeaderView;
    }

    public NestedScrollView getNestedScrollView() {
        return mNestedScrollView;
    }

    public RecyclerView getRecyclerView() {
        return mRecyclerView;
    }

    public void addContentView(View view) {
        mContentView.addView(view);
    }

    public void addContainerView(View view) {
        mContainerView.addView(view);
    }

    public void addPrefsContainer(View view) {
        mPrefsContainer.addView(view);
    }

    public void setAdapter(RecyclerView.Adapter<?> adapter) {
        mRecyclerView.setAdapter(adapter);
    }

    public void showHeaderView() {
        mHeaderView.setVisibility(View.VISIBLE);
    }

    public void showLoading() {
        mNestedScrollView.setVisibility(View.VISIBLE);
        mRecyclerView.setVisibility(View.GONE);
    }

    public void showPrefsContainer() {
        mNestedScrollView.setVisibility(View.VISIBLE);
        mRecyclerView.setVisibility(View.GONE);
    }

    public void showRecyclerView() {
        mNestedScrollView.setVisibility(View.GONE);
        mRecyclerView.setVisibility(View.VISIBLE);
    }

    public void resetUI() {
        mRecyclerView.removeAllViews();
    }
}
