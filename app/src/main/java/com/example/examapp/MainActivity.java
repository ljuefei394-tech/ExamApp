package com.example.examapp;

import android.os.Bundle;
import android.widget.FrameLayout;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import com.example.examapp.fragment.PracticeFragment;
import com.example.examapp.fragment.MistakeFragment;
import com.example.examapp.fragment.LibraryFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private FrameLayout container;
    private BottomNavigationView bottomNavigationView;

    private PracticeFragment practiceFragment;
    private MistakeFragment mistakeFragment;
    private LibraryFragment libraryFragment;

    private Fragment currentFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        initFragments();
        setupBottomNavigation();

        // 默认显示首页
        if (savedInstanceState == null) {
            switchFragment(practiceFragment);
        }
    }

    private void initViews() {
        container = findViewById(R.id.container);
        bottomNavigationView = findViewById(R.id.bottom_navigation);
    }

    private void initFragments() {
        practiceFragment = new PracticeFragment();
        mistakeFragment = new MistakeFragment();
        libraryFragment = new LibraryFragment();
    }

    private void setupBottomNavigation() {
        bottomNavigationView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_practice) {
                switchFragment(practiceFragment);
                return true;
            } else if (itemId == R.id.nav_mistake) {
                switchFragment(mistakeFragment);
                return true;
            } else if (itemId == R.id.nav_library) {
                switchFragment(libraryFragment);
                return true;
            }
            return false;
        });
    }

    private void switchFragment(Fragment fragment) {
        if (currentFragment == fragment) return;

        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (fragment.isAdded()) {
            if (currentFragment != null) {
                transaction.hide(currentFragment);
            }
            transaction.show(fragment);
        } else {
            if (currentFragment != null) {
                transaction.hide(currentFragment);
            }
            transaction.add(R.id.container, fragment);
        }
        transaction.commit();
        currentFragment = fragment;
    }
    

}