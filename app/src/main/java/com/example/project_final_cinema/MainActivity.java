package com.example.project_final_cinema;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.MovieApi;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
MovieApi api =
    ApiClient.createService(MovieApi.class);

api.testConnection("id,title", 1)
    .enqueue(new retrofit2.Callback<okhttp3.ResponseBody>() {

        @Override
        public void onResponse(
            retrofit2.Call<okhttp3.ResponseBody> call,
            retrofit2.Response<okhttp3.ResponseBody> response) {

            android.util.Log.d(
                "SUPABASE",
                "HTTP Status: " + response.code()
            );

            if (response.isSuccessful()
                    && response.body() != null) {

                try {
                    android.util.Log.d(
                        "SUPABASE",
                        response.body().string()
                    );
                } catch (java.io.IOException e) {
                    android.util.Log.e(
                        "SUPABASE", "Loi doc JSON", e
                    );
                }
            }
        }

        @Override
        public void onFailure(
            retrofit2.Call<okhttp3.ResponseBody> call,
            Throwable t) {

            android.util.Log.e(
                "SUPABASE",
                "Ket noi that bai", t
            );
        }
    });

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }
}