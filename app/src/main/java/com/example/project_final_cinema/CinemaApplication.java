package com.example.project_final_cinema;

import android.app.Application;

import com.example.project_final_cinema.data.MovieOverrideProvider;

public class CinemaApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        MovieOverrideProvider.initialize(this);
    }
}
