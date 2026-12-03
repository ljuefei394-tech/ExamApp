package com.example.examapp;

import android.os.Bundle;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.examapp.fragment.LibraryFragment;
import com.example.examapp.fragment.MistakeFragment;
import com.example.examapp.fragment.PracticeFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private static final String STATE_SELECTED_TAB = "selected_tab";
    private static final String TAG_PRACTICE = "tab_practice";
    private static final String TAG_MISTAKE = "tab_mistake";
    private static final String TAG_LIBRARY = "tab_library";

    private FrameLayout container;
    private BottomNavigationView bottomNavigationView;

    private PracticeFragment practiceFragment;
    private MistakeFragment mistakeFragment;
    private LibraryFragment libraryFragment;

    private Fragment currentFragment;
    private int selectedTabId = R.id.nav_practice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (savedInstanceState != null) {
            selectedTabId = savedInstanceState.getInt(STATE_SELECTED_TAB, R.id.nav_practice);
        }

        initViews();
        initFragments();
        restoreSelectedTab(selectedTabId);
        bottomNavigationView.setSelectedItemId(selectedTabId);
        setupBottomNavigation();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SELECTED_TAB, selectedTabId);
    }

    private void initViews() {
        container = findViewById(R.id.container);
        bottomNavigationView = findViewById(R.id.bottom_navigation);
    }

    private void initFragments() {
        FragmentManager fm = getSupportFragmentManager();
        Fragment existingPractice = fm.findFragmentByTag(TAG_PRACTICE);
        practiceFragment = existingPractice instanceof PracticeFragment
                ? (PracticeFragment) existingPractice
                : new PracticeFragment();

        Fragment existingMistake = fm.findFragmentByTag(TAG_MISTAKE);
        mistakeFragment = existingMistake instanceof MistakeFragment
                ? (MistakeFragment) existingMistake
                : new MistakeFragment();

        Fragment existingLibrary = fm.findFragmentByTag(TAG_LIBRARY);
        libraryFragment = existingLibrary instanceof LibraryFragment
                ? (LibraryFragment) existingLibrary
                : new LibraryFragment();
    }

    private void restoreSelectedTab(int tabId) {
        Fragment target = fragmentForTab(tabId);
        String targetTag = tagForTab(tabId);
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();

        syncTabFragmentVisibility(transaction, practiceFragment, target, TAG_PRACTICE);
        syncTabFragmentVisibility(transaction, mistakeFragment, target, TAG_MISTAKE);
        syncTabFragmentVisibility(transaction, libraryFragment, target, TAG_LIBRARY);

        if (!target.isAdded()) {
            transaction.add(R.id.container, target, targetTag);
        }
        transaction.commit();
        currentFragment = target;
    }

    private void syncTabFragmentVisibility(FragmentTransaction transaction,
                                           Fragment candidate,
                                           Fragment target,
                                           String tag) {
        if (!candidate.isAdded()) {
            return;
        }
        if (candidate == target) {
            transaction.show(candidate);
        } else {
            transaction.hide(candidate);
        }
    }

    private Fragment fragmentForTab(int tabId) {
        if (tabId == R.id.nav_mistake) {
            return mistakeFragment;
        }
        if (tabId == R.id.nav_library) {
            return libraryFragment;
        }
        return practiceFragment;
    }

    private String tagForTab(int tabId) {
        if (tabId == R.id.nav_mistake) {
            return TAG_MISTAKE;
        }
        if (tabId == R.id.nav_library) {
            return TAG_LIBRARY;
        }
        return TAG_PRACTICE;
    }

    private void setupBottomNavigation() {
        bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_practice || itemId == R.id.nav_mistake || itemId == R.id.nav_library) {
                selectedTabId = itemId;
                switchFragment(fragmentForTab(itemId), tagForTab(itemId));
                return true;
            }
            return false;
        });
    }

    private void switchFragment(Fragment fragment, String tag) {
        if (currentFragment == fragment) {
            return;
        }

        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (currentFragment != null) {
            transaction.hide(currentFragment);
        }
        if (fragment.isAdded()) {
            transaction.show(fragment);
        } else {
            transaction.add(R.id.container, fragment, tag);
        }
        transaction.commit();
        currentFragment = fragment;
    }
}
