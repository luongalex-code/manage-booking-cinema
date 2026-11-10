package com.example.project_final_cinema.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.repository.AuthRepository;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.google.gson.JsonObject;
import java.text.NumberFormat;
import java.util.Locale;

public final class AdminDashboardActivity extends AppCompatActivity {
    private AdminViewModel viewModel;
    @Override protected void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_admin_dashboard);viewModel=new ViewModelProvider(this,new AdminViewModel.Factory(this)).get(AdminViewModel.class);bindMenu();observe();}
    @Override protected void onResume(){super.onResume();if(viewModel!=null)viewModel.loadDashboard();}
    private void bindMenu(){open(R.id.admin_menu_movies,"movies");open(R.id.admin_menu_rooms,"rooms");open(R.id.admin_menu_seats,"seats");open(R.id.admin_menu_showtimes,"showtimes");open(R.id.admin_menu_bookings,"bookings");findViewById(R.id.btn_admin_logout).setOnClickListener(v->AuthRepository.getInstance(this).logout(r->{startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();}));}
    private void open(int id,String entity){findViewById(id).setOnClickListener(v->startActivity(new Intent(this,AdminManagementActivity.class).putExtra(AdminManagementActivity.EXTRA_ENTITY,entity)));}
    private void observe(){viewModel.getDashboard().observe(this,this::bindStats);viewModel.getLoading().observe(this,l->findViewById(R.id.progress_admin).setVisibility(Boolean.TRUE.equals(l)?View.VISIBLE:View.GONE));viewModel.getError().observe(this,e->{if(e!=null){Toast.makeText(this,e,Toast.LENGTH_LONG).show();if(e.toLowerCase(Locale.ROOT).contains("quyền quản trị")){startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();}}});}
    private void bindStats(JsonObject j){if(j==null)return;stat(R.id.stat_movies,"Phim đang quản lý",value(j,"movies"));stat(R.id.stat_showtimes,"Suất sắp chiếu",value(j,"upcoming_showtimes"));stat(R.id.stat_bookings,"Booking xác nhận",value(j,"confirmed_bookings"));stat(R.id.stat_revenue,"Doanh thu ghi nhận",NumberFormat.getInstance(new Locale("vi","VN")).format(value(j,"revenue_vnd"))+" đ");}
    private void stat(int rootId,String label,Object value){View root=findViewById(rootId);((TextView)root.findViewById(R.id.tv_stat_label)).setText(label);((TextView)root.findViewById(R.id.tv_stat_value)).setText(String.valueOf(value));}
    private long value(JsonObject j,String key){try{return j.get(key).getAsLong();}catch(Exception e){return 0;}}
}
