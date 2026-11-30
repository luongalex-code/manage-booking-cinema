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
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AdminManagementActivity extends AppCompatActivity {
    public static final String EXTRA_ENTITY="admin_entity";
    private static final Map<String,String> TITLES=new HashMap<>(); static{TITLES.put("movies","Quản lý phim");TITLES.put("cinemas","Cụm rạp");TITLES.put("rooms","Phòng chiếu");TITLES.put("seats","Danh sách ghế");TITLES.put("showtimes","Lịch chiếu và giá");TITLES.put("bookings","Booking hệ thống");}
    private String entity; private AdminViewModel viewModel; private AdminEntityAdapter adapter;
    private Spinner cinemaFilter, roomFilter;
    private List<JsonObject> currentItems=Collections.emptyList();
    private boolean bindingFilters;
    @Override protected void onCreate(Bundle s){super.onCreate(s);EdgeToEdge.enable(this);setContentView(R.layout.activity_admin_management);ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.adminManagementRoot),(view,insets)->{Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars());view.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});entity=getIntent().getStringExtra(EXTRA_ENTITY);if(!TITLES.containsKey(entity)){finish();return;}((TextView)findViewById(R.id.tv_admin_management_title)).setText(TITLES.get(entity));adapter=new AdminEntityAdapter(entity,new AdminEntityAdapter.Listener(){public void onOpen(JsonObject item){openItem(item);}public void onAction(JsonObject item){confirmAction(item);}});RecyclerView rv=findViewById(R.id.rv_admin_entities);rv.setLayoutManager(new LinearLayoutManager(this));rv.setAdapter(adapter);setupHierarchyFilters();viewModel=new ViewModelProvider(this,new AdminViewModel.Factory(this)).get(AdminViewModel.class);observe();findViewById(R.id.btn_admin_back).setOnClickListener(v->finish());findViewById(R.id.btn_admin_refresh).setOnClickListener(v->viewModel.load(entity));findViewById(R.id.btn_admin_add).setVisibility("bookings".equals(entity)?View.GONE:View.VISIBLE);findViewById(R.id.btn_admin_add).setOnClickListener(v->openEditor(null));((EditText)findViewById(R.id.et_admin_search)).addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence x,int a,int b,int c){}public void onTextChanged(CharSequence x,int a,int b,int c){adapter.filter(x.toString());updateEmpty();}public void afterTextChanged(Editable e){}});}
    @Override protected void onResume(){super.onResume();if(viewModel!=null)AdminAccessGuard.verify(this,()->viewModel.load(entity));}
    private void observe(){viewModel.getItems().observe(this,list->{currentItems=list==null?Collections.emptyList():list;adapter.setItems(currentItems);bindHierarchyChoices();updateEmpty();});viewModel.getLoading().observe(this,l->findViewById(R.id.progress_admin_list).setVisibility(Boolean.TRUE.equals(l)?View.VISIBLE:View.GONE));viewModel.getError().observe(this,e->{if(e!=null)Toast.makeText(this,e,Toast.LENGTH_LONG).show();});viewModel.getErrorStatus().observe(this,s->{if(s!=null)AdminAccessGuard.handleStatus(this,s);});}

    private void setupHierarchyFilters(){
        View container=findViewById(R.id.admin_hierarchy_filters);
        if(!"rooms".equals(entity)&&!"seats".equals(entity)){container.setVisibility(View.GONE);return;}
        container.setVisibility(View.VISIBLE);cinemaFilter=findViewById(R.id.sp_admin_filter_cinema);roomFilter=findViewById(R.id.sp_admin_filter_room);
        roomFilter.setVisibility("seats".equals(entity)?View.VISIBLE:View.GONE);
        cinemaFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(bindingFilters)return;if("seats".equals(entity)){bindingFilters=true;bindRoomChoices("");bindingFilters=false;}applyHierarchyFilter();}});
        roomFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(!bindingFilters)applyHierarchyFilter();}});
    }

    private void bindHierarchyChoices(){
        if(cinemaFilter==null)return;bindingFilters=true;
        String previous=selectedValue(cinemaFilter);List<FilterChoice> cinemas=new ArrayList<>();cinemas.add(new FilterChoice("","Tất cả cụm rạp"));
        LinkedHashMap<String,String> unique=new LinkedHashMap<>();for(JsonObject o:currentItems){String value=raw(o,"cinema_id");if(!value.isEmpty())unique.put(value,raw(o,"cinema_name"));}
        for(Map.Entry<String,String> e:unique.entrySet())cinemas.add(new FilterChoice(e.getKey(),e.getValue()));setChoices(cinemaFilter,cinemas,previous);
        if("seats".equals(entity))bindRoomChoices(selectedValue(roomFilter));bindingFilters=false;applyHierarchyFilter();
    }

    private void bindRoomChoices(String previous){
        if(roomFilter==null)return;String cinema=selectedValue(cinemaFilter);List<FilterChoice> rooms=new ArrayList<>();rooms.add(new FilterChoice("","Tất cả phòng"));LinkedHashMap<String,String> unique=new LinkedHashMap<>();
        for(JsonObject o:currentItems)if(cinema.isEmpty()||cinema.equals(raw(o,"cinema_id")))unique.put(raw(o,"room_id"),raw(o,"room_name"));
        for(Map.Entry<String,String> e:unique.entrySet())if(!e.getKey().isEmpty())rooms.add(new FilterChoice(e.getKey(),e.getValue()));setChoices(roomFilter,rooms,previous);
    }

    private void applyHierarchyFilter(){if(cinemaFilter==null)return;adapter.filterHierarchy(selectedValue(cinemaFilter),"seats".equals(entity)?selectedValue(roomFilter):"");updateEmpty();}
    private void updateEmpty(){findViewById(R.id.tv_admin_empty).setVisibility(adapter.getShownCount()==0?View.VISIBLE:View.GONE);}
    private void setChoices(Spinner spinner,List<FilterChoice> data,String selected){ArrayAdapter<FilterChoice> a=new ArrayAdapter<FilterChoice>(this,android.R.layout.simple_spinner_dropdown_item,data){@Override public View getView(int p,View c,android.view.ViewGroup parent){return style(super.getView(p,c,parent));}@Override public View getDropDownView(int p,View c,android.view.ViewGroup parent){View v=style(super.getDropDownView(p,c,parent));v.setBackgroundColor(getColor(R.color.surface_container));return v;}private View style(View v){if(v instanceof TextView){((TextView)v).setTextColor(Color.WHITE);((TextView)v).setTextSize(14);}return v;}};spinner.setAdapter(a);for(int i=0;i<data.size();i++)if(data.get(i).value.equals(selected)){spinner.setSelection(i);break;}}
    private static String selectedValue(Spinner s){Object o=s==null?null:s.getSelectedItem();return o instanceof FilterChoice?((FilterChoice)o).value:"";}
    private static String raw(JsonObject o,String key){JsonElement e=o.get(key);return e==null||e.isJsonNull()?"":e.getAsString();}
    private static final class FilterChoice{final String value,label;FilterChoice(String value,String label){this.value=value;this.label=label;}@Override public String toString(){return label;}}
    private void openItem(JsonObject item){if("bookings".equals(entity))showBooking(item);else openEditor(item);}
    private void openEditor(JsonObject item){Intent i=new Intent(this,AdminEditorActivity.class).putExtra(AdminEditorActivity.EXTRA_ENTITY,entity);if(item!=null)i.putExtra(AdminEditorActivity.EXTRA_ITEM_JSON,item.toString());startActivity(i);}
    private void confirmAction(JsonObject item){String id=AdminEntityAdapter.s(item,"id");String title="bookings".equals(entity)?"Hủy booking?":"Xác nhận thay đổi?";String msg="bookings".equals(entity)?"Booking "+AdminEntityAdapter.s(item,"booking_code")+" sẽ bị hủy, ticket bị vô hiệu và ghế được trả lại.":"Dữ liệu sẽ được vô hiệu hóa thay vì xóa cứng để bảo toàn lịch sử hệ thống.";showDialog(title,msg,true,()->{if("bookings".equals(entity))viewModel.cancelBooking(id);else viewModel.archive(id);});}
    private void showBooking(JsonObject o){String msg="Khách hàng: "+AdminEntityAdapter.s(o,"customer_name")+"\nEmail: "+AdminEntityAdapter.s(o,"customer_email")+"\nPhim: "+AdminEntityAdapter.s(o,"movie_title")+"\nRạp/phòng: "+AdminEntityAdapter.s(o,"cinema_name")+" • "+AdminEntityAdapter.s(o,"room_name")+"\nGhế: "+AdminEntityAdapter.s(o,"seats")+"\nTrạng thái: "+AdminEntityAdapter.s(o,"status");showDialog(AdminEntityAdapter.s(o,"booking_code"),msg,false,null);}
    private void showDialog(String title,String message,boolean confirm,Runnable action){Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(R.layout.dialog_admin_confirm);((TextView)d.findViewById(R.id.tv_admin_dialog_title)).setText(title);((TextView)d.findViewById(R.id.tv_admin_dialog_message)).setText(message);Button ok=d.findViewById(R.id.btn_admin_dialog_confirm);ok.setVisibility(confirm?View.VISIBLE:View.GONE);d.findViewById(R.id.btn_admin_dialog_cancel).setOnClickListener(v->d.dismiss());ok.setOnClickListener(v->{d.dismiss();if(action!=null)action.run();});d.show();Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));WindowManager.LayoutParams p=w.getAttributes();p.width=WindowManager.LayoutParams.MATCH_PARENT;p.dimAmount=.72f;w.setAttributes(p);}}
}
