package com.example.project_final_cinema.ui.admin;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class AdminManagementActivity extends AppCompatActivity {
    public static final String EXTRA_ENTITY="admin_entity";
    private static final Map<String,String> TITLES=new HashMap<>(); static{TITLES.put("movies","Quản lý phim");TITLES.put("rooms","Phòng chiếu");TITLES.put("seats","Danh sách ghế");TITLES.put("showtimes","Lịch chiếu và giá");TITLES.put("bookings","Booking hệ thống");}
    private String entity; private AdminViewModel viewModel; private AdminEntityAdapter adapter;
    @Override protected void onCreate(Bundle s){super.onCreate(s);setContentView(R.layout.activity_admin_management);entity=getIntent().getStringExtra(EXTRA_ENTITY);if(!TITLES.containsKey(entity)){finish();return;}((TextView)findViewById(R.id.tv_admin_management_title)).setText(TITLES.get(entity));adapter=new AdminEntityAdapter(entity,new AdminEntityAdapter.Listener(){public void onOpen(JsonObject item){openItem(item);}public void onAction(JsonObject item){confirmAction(item);}});RecyclerView rv=findViewById(R.id.rv_admin_entities);rv.setLayoutManager(new LinearLayoutManager(this));rv.setAdapter(adapter);viewModel=new ViewModelProvider(this,new AdminViewModel.Factory(this)).get(AdminViewModel.class);observe();findViewById(R.id.btn_admin_back).setOnClickListener(v->finish());findViewById(R.id.btn_admin_refresh).setOnClickListener(v->viewModel.load(entity));findViewById(R.id.btn_admin_add).setVisibility("bookings".equals(entity)?View.GONE:View.VISIBLE);findViewById(R.id.btn_admin_add).setOnClickListener(v->openEditor(null));((EditText)findViewById(R.id.et_admin_search)).addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence x,int a,int b,int c){}public void onTextChanged(CharSequence x,int a,int b,int c){adapter.filter(x.toString());}public void afterTextChanged(Editable e){}});}
    @Override protected void onResume(){super.onResume();if(viewModel!=null)viewModel.load(entity);}
    private void observe(){viewModel.getItems().observe(this,list->{adapter.setItems(list);findViewById(R.id.tv_admin_empty).setVisibility(list==null||list.isEmpty()?View.VISIBLE:View.GONE);});viewModel.getLoading().observe(this,l->findViewById(R.id.progress_admin_list).setVisibility(Boolean.TRUE.equals(l)?View.VISIBLE:View.GONE));viewModel.getError().observe(this,e->{if(e!=null)Toast.makeText(this,e,Toast.LENGTH_LONG).show();});}
    private void openItem(JsonObject item){if("bookings".equals(entity))showBooking(item);else openEditor(item);}
    private void openEditor(JsonObject item){Intent i=new Intent(this,AdminEditorActivity.class).putExtra(AdminEditorActivity.EXTRA_ENTITY,entity);if(item!=null)i.putExtra(AdminEditorActivity.EXTRA_ITEM_JSON,item.toString());startActivity(i);}
    private void confirmAction(JsonObject item){String id=AdminEntityAdapter.s(item,"id");String title="bookings".equals(entity)?"Hủy booking?":"Xác nhận thay đổi?";String msg="bookings".equals(entity)?"Booking "+AdminEntityAdapter.s(item,"booking_code")+" sẽ bị hủy, ticket bị vô hiệu và ghế được trả lại.":"Dữ liệu sẽ được vô hiệu hóa thay vì xóa cứng để bảo toàn lịch sử hệ thống.";showDialog(title,msg,true,()->{if("bookings".equals(entity))viewModel.cancelBooking(id);else viewModel.archive(id);});}
    private void showBooking(JsonObject o){String msg="Khách hàng: "+AdminEntityAdapter.s(o,"customer_name")+"\nEmail: "+AdminEntityAdapter.s(o,"customer_email")+"\nPhim: "+AdminEntityAdapter.s(o,"movie_title")+"\nRạp/phòng: "+AdminEntityAdapter.s(o,"cinema_name")+" • "+AdminEntityAdapter.s(o,"room_name")+"\nGhế: "+AdminEntityAdapter.s(o,"seats")+"\nTrạng thái: "+AdminEntityAdapter.s(o,"status");showDialog(AdminEntityAdapter.s(o,"booking_code"),msg,false,null);}
    private void showDialog(String title,String message,boolean confirm,Runnable action){Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(R.layout.dialog_admin_confirm);((TextView)d.findViewById(R.id.tv_admin_dialog_title)).setText(title);((TextView)d.findViewById(R.id.tv_admin_dialog_message)).setText(message);Button ok=d.findViewById(R.id.btn_admin_dialog_confirm);ok.setVisibility(confirm?View.VISIBLE:View.GONE);d.findViewById(R.id.btn_admin_dialog_cancel).setOnClickListener(v->d.dismiss());ok.setOnClickListener(v->{d.dismiss();if(action!=null)action.run();});d.show();Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));WindowManager.LayoutParams p=w.getAttributes();p.width=WindowManager.LayoutParams.MATCH_PARENT;p.dimAmount=.72f;w.setAttributes(p);}}
}
