package com.example.project_final_cinema.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class AdminEntityAdapter extends RecyclerView.Adapter<AdminEntityAdapter.Holder> {
    interface Listener { void onOpen(JsonObject item); void onAction(JsonObject item); }
    private final String entity;
    private final Listener listener;
    private final List<JsonObject> all = new ArrayList<>();
    private final List<JsonObject> shown = new ArrayList<>();
    private String query = "";
    private String cinemaFilter = "";
    private String roomFilter = "";

    AdminEntityAdapter(String entity, Listener listener) { this.entity=entity; this.listener=listener; }
    void setItems(List<JsonObject> items) { all.clear(); if(items!=null) all.addAll(items); applyFilters(); }
    void filter(String query) {
        this.query=query==null?"":query.trim().toLowerCase(Locale.ROOT); applyFilters();
    }
    void filterHierarchy(String cinema, String room) {
        cinemaFilter=cinema==null?"":cinema; roomFilter=room==null?"":room; applyFilters();
    }
    private void applyFilters() {
        shown.clear();
        for(JsonObject item:all) {
            if(!query.isEmpty()&&!item.toString().toLowerCase(Locale.ROOT).contains(query))continue;
            if(!matchesHierarchy(entity,item,cinemaFilter,roomFilter))continue;
            shown.add(item);
        }
        notifyDataSetChanged();
    }
    int getShownCount(){return shown.size();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent,int viewType){return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_admin_entity,parent,false));}
    @Override public void onBindViewHolder(@NonNull Holder h,int p){h.bind(shown.get(p));}
    @Override public int getItemCount(){return shown.size();}

    final class Holder extends RecyclerView.ViewHolder {
        final TextView title,subtitle,meta,status; final Button edit,action;
        Holder(View v){super(v);title=v.findViewById(R.id.tv_admin_item_title);subtitle=v.findViewById(R.id.tv_admin_item_subtitle);meta=v.findViewById(R.id.tv_admin_item_meta);status=v.findViewById(R.id.tv_admin_item_status);edit=v.findViewById(R.id.btn_admin_item_edit);action=v.findViewById(R.id.btn_admin_item_action);v.setOnClickListener(x->open());edit.setOnClickListener(x->open());action.setOnClickListener(x->{int p=getBindingAdapterPosition();if(p!=RecyclerView.NO_POSITION)listener.onAction(shown.get(p));});}
        void open(){int p=getBindingAdapterPosition();if(p!=RecyclerView.NO_POSITION)listener.onOpen(shown.get(p));}
        void bind(JsonObject o){
            switch(entity){
                case "movies": title.setText(s(o,"title")); subtitle.setText(duration(o)+" • Khởi chiếu "+s(o,"release_date")); meta.setText(s(o,"age_rating")+" • "+s(o,"language_code")+" • "+s(o,"country_code")); status.setText(s(o,"publication_status")); action.setText("LƯU TRỮ"); break;
                case "cinemas": title.setText(s(o,"name")); subtitle.setText(s(o,"address_line")+" • "+s(o,"city")); meta.setText(s(o,"time_zone")); status.setText(b(o,"is_active")?"Đang hoạt động":"Đã tắt"); action.setText("VÔ HIỆU"); break;
                case "rooms": title.setText(s(o,"name")); subtitle.setText(s(o,"cinema_name")+" • "+s(o,"screen_type")); meta.setText(n(o,"seat_count")+" ghế"); status.setText(b(o,"is_active")?"Đang hoạt động":"Đã tắt"); action.setText("VÔ HIỆU"); break;
                case "seats": title.setText("Ghế "+s(o,"seat_code")); subtitle.setText(s(o,"room_name")+" • "+s(o,"cinema_name")); meta.setText(s(o,"seat_category")+(b(o,"is_accessible")?" • Hỗ trợ tiếp cận":"")); status.setText(b(o,"is_active")?"Hoạt động":"Đã tắt"); action.setText("VÔ HIỆU"); break;
                case "showtimes": title.setText(s(o,"movie_title")); subtitle.setText(s(o,"room_name")+" • "+s(o,"cinema_name")); meta.setText(formatDate(s(o,"starts_at"))+" • Từ "+money(n(o,"standard_price"))); status.setText(s(o,"status")); action.setText("HỦY SUẤT"); break;
                default: title.setText(s(o,"booking_code")); subtitle.setText(s(o,"customer_name")+" • "+s(o,"movie_title")); meta.setText(formatDate(s(o,"starts_at"))+" • Ghế "+s(o,"seats")+" • "+money(n(o,"total_vnd"))); status.setText(s(o,"status")); action.setText("HỦY ĐƠN"); break;
            }
            boolean actionable=!"bookings".equals(entity)||isCancellable(s(o,"status")); action.setVisibility(actionable?View.VISIBLE:View.GONE); edit.setText("bookings".equals(entity)?"XEM":"SỬA");
        }
    }
    private static boolean isCancellable(String s){return "CONFIRMED".equals(s)||"PENDING_PAYMENT".equals(s)||"PAYMENT_REVIEW".equals(s);}
    static String s(JsonObject o,String k){JsonElement e=o.get(k);return e==null||e.isJsonNull()?"—":e.getAsString();}
    private static String raw(JsonObject o,String k){JsonElement e=o.get(k);return e==null||e.isJsonNull()?"":e.getAsString();}
    static boolean matchesHierarchy(String entity,JsonObject item,String cinema,String room){String cinemaValue="seats".equals(entity)?raw(item,"cinema_name"):raw(item,"cinema_id");return(cinema==null||cinema.isEmpty()||cinema.equals(cinemaValue))&&(room==null||room.isEmpty()||room.equals(raw(item,"room_id")));}
    static long n(JsonObject o,String k){try{JsonElement e=o.get(k);return e==null||e.isJsonNull()?0:e.getAsLong();}catch(Exception x){return 0;}}
    static boolean b(JsonObject o,String k){try{JsonElement e=o.get(k);return e!=null&&!e.isJsonNull()&&e.getAsBoolean();}catch(Exception x){return false;}}
    private static String duration(JsonObject o){long d=n(o,"duration_minutes");return d>0?d+" phút":"Chưa có thời lượng";}
    private static String money(long value){return NumberFormat.getInstance(new Locale("vi","VN")).format(value)+" đ";}
    private static String formatDate(String iso){if(iso==null||"—".equals(iso))return "—";return iso.replace('T',' ').replace("+00:00","");}
}
