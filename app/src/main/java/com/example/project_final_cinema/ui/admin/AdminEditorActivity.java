package com.example.project_final_cinema.ui.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.network.AdminApi;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.repository.AdminRepository;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import retrofit2.Call;

/** Form thêm/sửa dùng chung, chỉ gửi các trường được RPC quản trị cho phép. */
public final class AdminEditorActivity extends AppCompatActivity {
    public static final String EXTRA_ENTITY = "admin_entity";
    public static final String EXTRA_ITEM_JSON = "admin_item_json";

    private final Map<String, EditText> inputs = new HashMap<>();
    private final Map<String, Spinner> spinners = new HashMap<>();
    private final Map<String, SwitchMaterial> switches = new HashMap<>();
    private final Map<String, List<Choice>> choices = new HashMap<>();
    private final Map<String, Integer> movieDurations = new HashMap<>();
    private final List<Call<?>> calls = new ArrayList<>();
    private LinearLayout fields;
    private AdminRepository repository;
    private JsonObject item = new JsonObject();
    private String entity;
    private boolean saving;
    private boolean formLoaded;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_editor);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.adminEditorRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        entity = getIntent().getStringExtra(EXTRA_ENTITY);
        if (!isEditable(entity)) { finish(); return; }
        String raw = getIntent().getStringExtra(EXTRA_ITEM_JSON);
        if (raw != null) try { item = JsonParser.parseString(raw).getAsJsonObject(); }
        catch (Exception ignored) { finish(); return; }

        ApiClient.initialize(getApplicationContext());
        repository = new AdminRepository(ApiClient.createService(AdminApi.class));
        fields = findViewById(R.id.admin_editor_fields);
        ((TextView) findViewById(R.id.tv_admin_editor_title)).setText(
                (hasValue(item, "id") ? "Cập nhật " : "Thêm ") + entityLabel(entity));
        findViewById(R.id.btn_admin_editor_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_admin_editor_save).setOnClickListener(v -> save());
        setBusy(true);
    }

    @Override protected void onStart() {
        super.onStart();
        AdminAccessGuard.verify(this, () -> {
            if (!formLoaded) {
                formLoaded = true;
                loadReferences();
            }
        });
    }

    private void loadReferences() {
        setBusy(true);
        if ("rooms".equals(entity)) loadList("cinemas", list -> {
            choices.put("cinema_id", toChoices(list, "id", "name", null, "is_active", "true")); buildForm();
        });
        else if ("seats".equals(entity)) loadList("cinemas", cinemas -> {
            choices.put("cinema_id", toChoices(cinemas, "id", "name", null, "is_active", "true"));
            loadList("rooms", rooms -> { choices.put("all_room_id", toRoomChoices(rooms)); buildForm(); });
        });
        else if ("showtimes".equals(entity)) loadList("movies", movies -> {
            for (JsonElement e : movies) if (e.isJsonObject()) {
                JsonObject movie = e.getAsJsonObject();
                movieDurations.put(get(movie, "id"), integer(movie, "duration_minutes"));
            }
            choices.put("movie_id", toChoices(movies, "id", "title", null, "publication_status", "PUBLISHED"));
            loadList("rooms", rooms -> {
                choices.put("room_id", toChoices(rooms, "id", "name", "cinema_name", "is_active", "true")); buildForm();
            });
        }); else buildForm();
    }

    private interface ListConsumer { void accept(JsonArray list); }
    private void loadList(String name, ListConsumer consumer) {
        Call<JsonArray> call = repository.list(name, result -> {
            if (isFinishing() || isDestroyed()) return;
            if (!result.isSuccess()) { setBusy(false); if (!AdminAccessGuard.handleStatus(this,result.getHttpStatus())) showError(result.getMessage()); return; }
            consumer.accept(result.getData());
        });
        if (call != null) calls.add(call);
    }

    private void buildForm() {
        fields.removeAllViews(); inputs.clear(); spinners.clear(); switches.clear();
        addInfo("Các trường có dấu * là bắt buộc. Dữ liệu sẽ được kiểm tra lại trên máy chủ trước khi lưu.");
        switch (entity) {
            case "cinemas":
                addInput("name", "Tên cụm rạp *", text("name"), false, false);
                addInput("address_line", "Địa chỉ *", text("address_line"), false, false);
                addInput("ward", "Phường/Xã", text("ward"), false, false);
                addInput("city", "Thành phố *", text("city"), false, false);
                addInput("country_code", "Mã quốc gia", valueOr("country_code", "VN"), false, false);
                addInput("time_zone", "Múi giờ IANA", valueOr("time_zone", "Asia/Ho_Chi_Minh"), false, false);
                addSwitch("is_active", "Cụm rạp đang hoạt động", boolOr("is_active", true));
                break;
            case "movies":
                addInput("title", "Tên phim *", text("title"), false, false);
                addInput("original_title", "Tên gốc", text("original_title"), false, false);
                addInput("synopsis", "Nội dung phim", text("synopsis"), false, true);
                addInput("duration_minutes", "Thời lượng (phút) *", text("duration_minutes"), true, false);
                addInput("release_date", "Ngày khởi chiếu (yyyy-MM-dd)", text("release_date"), false, false);
                enableDatePicker("release_date");
                addInput("age_rating", "Giới hạn tuổi (P, K, T13, T16, T18)", text("age_rating"), false, false);
                addInput("language_code", "Mã ngôn ngữ (vi, en...)", text("language_code"), false, false);
                addInput("country_code", "Mã quốc gia (VN, US...)", text("country_code"), false, false);
                addInput("poster_path", "Đường dẫn poster", text("poster_path"), false, false);
                addInput("backdrop_path", "Đường dẫn ảnh nền", text("backdrop_path"), false, false);
                addInput("trailer_url", "Liên kết trailer", text("trailer_url"), false, false);
                addSpinner("publication_status", "Trạng thái xuất bản *",
                        values("DRAFT", "Bản nháp", "PUBLISHED", "Đang phát hành", "ARCHIVED", "Lưu trữ"), valueOr("publication_status", "DRAFT"));
                break;
            case "rooms":
                addSpinner("cinema_id", "Cụm rạp *", choices.get("cinema_id"), text("cinema_id"));
                addInput("name", "Tên phòng *", text("name"), false, false);
                addSpinner("screen_type", "Loại màn hình *",
                        values("STANDARD", "Tiêu chuẩn", "IMAX", "IMAX", "THREE_D", "3D", "VIP", "VIP"), valueOr("screen_type", "STANDARD"));
                addSwitch("is_active", "Phòng đang hoạt động", boolOr("is_active", true));
                break;
            case "seats":
                String selectedRoom=text("room_id");
                String selectedCinema=parentOf(choices.get("all_room_id"),selectedRoom);
                if(selectedCinema.isEmpty()&&choices.get("cinema_id")!=null&&!choices.get("cinema_id").isEmpty())selectedCinema=choices.get("cinema_id").get(0).value;
                addSpinner("cinema_id", "Cụm rạp *", choices.get("cinema_id"), selectedCinema);
                addSpinner("room_id", "Phòng chiếu thuộc cụm rạp *", childrenOf(choices.get("all_room_id"),selectedCinema), selectedRoom);
                spinners.get("cinema_id").setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){Choice cinema=(Choice)p.getSelectedItem();Spinner room=spinners.get("room_id");String keep=room==null?"":selectedChoice(room);if(room!=null)bindSpinner(room,childrenOf(choices.get("all_room_id"),cinema==null?"":cinema.value),keep);}});
                addInput("row_label", "Hàng ghế (A, B, C...) *", text("row_label"), false, false);
                addInput("seat_number", "Số ghế *", text("seat_number"), true, false);
                if (!hasValue(item, "id")) {
                    addInput("seat_number_end", "Tạo đến số ghế (để trống nếu chỉ tạo 1 ghế)", "", true, false);
                    addInfo("Có thể tạo tối đa 50 ghế liên tiếp trong một lần. Nếu một số ghế đã tồn tại, toàn bộ lô sẽ không được tạo.");
                }
                addSpinner("seat_category", "Hạng ghế *",
                        values("STANDARD", "Tiêu chuẩn", "VIP", "VIP"), valueOr("seat_category", "STANDARD"));
                addSwitch("is_accessible", "Ghế hỗ trợ tiếp cận", boolOr("is_accessible", false));
                addSwitch("is_active", "Ghế đang hoạt động", boolOr("is_active", true));
                break;
            case "showtimes":
                addSpinner("movie_id", "Phim *", choices.get("movie_id"), text("movie_id"));
                addSpinner("room_id", "Phòng chiếu *", choices.get("room_id"), text("room_id"));
                addInput("starts_at", "Bắt đầu (yyyy-MM-dd HH:mm) *", displayDate(text("starts_at")), false, false);
                addInput("ends_at", "Kết thúc (yyyy-MM-dd HH:mm) *", displayDate(text("ends_at")), false, false);
                enableDateTimePicker("starts_at", false);
                enableDateTimePicker("ends_at", false);
                addSpinner("status", "Trạng thái *", values("SCHEDULED", "Đã lên lịch", "CANCELLED", "Đã hủy"), valueOr("status", "SCHEDULED"));
                addInput("sales_open_at", "Mở bán (yyyy-MM-dd HH:mm, có thể trống)", displayDate(text("sales_open_at")), false, false);
                addInput("sales_close_at", "Đóng bán (mặc định giờ bắt đầu)", displayDate(text("sales_close_at")), false, false);
                enableDateTimePicker("sales_open_at", true);
                enableDateTimePicker("sales_close_at", true);
                addInput("standard_price", "Giá ghế tiêu chuẩn (VND) *", text("standard_price"), true, false);
                addInput("vip_price", "Giá ghế VIP (VND) *", text("vip_price"), true, false);
                addInfo("Hệ thống không cho phép trùng lịch trong cùng phòng và không cho đổi suất đã có booking xác nhận.");
                break;
        }
        setBusy(false);
    }

    private void save() {
        if (saving) return;
        JsonObject payload = new JsonObject();
        if (hasValue(item, "id")) payload.addProperty("id", text("id"));
        for (Map.Entry<String, EditText> e : inputs.entrySet()) payload.addProperty(e.getKey(), e.getValue().getText().toString().trim());
        for (Map.Entry<String, Spinner> e : spinners.entrySet()) {
            Choice choice = (Choice) e.getValue().getSelectedItem();
            payload.addProperty(e.getKey(), choice == null ? "" : choice.value);
        }
        if ("seats".equals(entity)) payload.remove("cinema_id");
        for (Map.Entry<String, SwitchMaterial> e : switches.entrySet()) payload.addProperty(e.getKey(), e.getValue().isChecked());
        if ("showtimes".equals(entity)) normalizeShowtime(payload);
        String validation = validate(payload);
        if (validation != null) { showError(validation); return; }
        saving = true; setBusy(true);
        Call<JsonObject> call = repository.save(entity, payload, result -> {
            if (isFinishing() || isDestroyed()) return;
            saving = false; setBusy(false);
            if (!result.isSuccess()) { if (!AdminAccessGuard.handleStatus(this,result.getHttpStatus())) showError(result.getMessage()); return; }
            int created = result.getData().has("created_count") ? result.getData().get("created_count").getAsInt() : 1;
            Toast.makeText(this, created > 1 ? "Đã tạo " + created + " ghế thành công." : "Đã lưu dữ liệu thành công.", Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK); finish();
        });
        if (call != null) calls.add(call);
    }

    private String validate(JsonObject p) {
        if ("cinemas".equals(entity)) {
            if (blank(p, "name") || blank(p, "address_line") || blank(p, "city"))
                return "Tên, địa chỉ và thành phố là bắt buộc.";
        } else if ("movies".equals(entity)) {
            if (blank(p, "title")) return "Vui lòng nhập tên phim.";
            int duration = integer(p, "duration_minutes");
            if (duration < 1 || duration > 600) return "Thời lượng phim phải từ 1 đến 600 phút.";
            String date = string(p, "release_date");
            if (!date.isEmpty() && !date.matches("\\d{4}-\\d{2}-\\d{2}")) return "Ngày khởi chiếu phải có dạng yyyy-MM-dd.";
        } else if ("rooms".equals(entity)) {
            if (blank(p, "cinema_id")) return "Vui lòng chọn cụm rạp.";
            if (blank(p, "name")) return "Vui lòng nhập tên phòng.";
        } else if ("seats".equals(entity)) {
            if (blank(p, "room_id")) return "Vui lòng chọn phòng chiếu.";
            int first = integer(p, "seat_number");
            int last = blank(p, "seat_number_end") ? first : integer(p, "seat_number_end");
            if (blank(p, "row_label") || !validSeatRange(first, last))
                return "Khoảng số ghế phải tăng dần và tối đa 50 ghế.";
        } else if ("showtimes".equals(entity)) {
            if (blank(p, "movie_id") || blank(p, "room_id")) return "Vui lòng chọn phim và phòng chiếu.";
            if (!validIso(string(p, "starts_at")) || !validIso(string(p, "ends_at"))) return "Thời gian phải có dạng yyyy-MM-dd HH:mm.";
            if (longValue(p, "standard_price") <= 0 || longValue(p, "vip_price") <= 0) return "Giá vé phải lớn hơn 0.";
        }
        return null;
    }

    private void normalizeShowtime(JsonObject p) {
        for (String key : new String[]{"starts_at", "ends_at", "sales_open_at", "sales_close_at"}) {
            String value = string(p, key);
            if (value.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}")) p.addProperty(key, value.replace(' ', 'T') + ":00+07:00");
        }
        if (blank(p, "sales_close_at")) p.addProperty("sales_close_at", string(p, "starts_at"));
    }

    private void addInput(String key, String label, String value, boolean numeric, boolean multiline) {
        addLabel(label); EditText input = new EditText(this); input.setText(value); input.setTextColor(getColor(R.color.text_primary));
        input.setHintTextColor(getColor(R.color.text_tertiary)); input.setTextSize(15); input.setPadding(dp(14), dp(11), dp(14), dp(11));
        input.setBackgroundResource(R.drawable.bg_input); input.setSingleLine(!multiline); input.setMinHeight(dp(multiline ? 96 : 50));
        if (multiline) { input.setGravity(android.view.Gravity.TOP); input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE); }
        else if (numeric) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        else input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        fields.addView(input, params(0)); inputs.put(key, input);
    }

    private void enableDatePicker(String key) {
        EditText input = inputs.get(key); if (input == null) return;
        makePickerOnly(input);
        input.setOnClickListener(v -> {
            Calendar value = parseCalendar(input.getText().toString(), "yyyy-MM-dd");
            new DatePickerDialog(this, (picker, year, month, day) -> {
                value.set(year, month, day);
                input.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(value.getTime()));
            }, value.get(Calendar.YEAR), value.get(Calendar.MONTH), value.get(Calendar.DAY_OF_MONTH)).show();
        });
    }

    private void enableDateTimePicker(String key, boolean optional) {
        EditText input = inputs.get(key); if (input == null) return;
        makePickerOnly(input);
        if (optional) input.setOnLongClickListener(v -> { input.setText(""); return true; });
        input.setOnClickListener(v -> {
            Calendar value = parseCalendar(input.getText().toString(), "yyyy-MM-dd HH:mm");
            new DatePickerDialog(this, (picker, year, month, day) -> {
                value.set(year, month, day);
                new TimePickerDialog(this, (timePicker, hour, minute) -> {
                    value.set(Calendar.HOUR_OF_DAY, hour); value.set(Calendar.MINUTE, minute); value.set(Calendar.SECOND, 0);
                    input.setText(formatDateTime(value));
                    if ("starts_at".equals(key)) suggestEndTime(value);
                }, value.get(Calendar.HOUR_OF_DAY), value.get(Calendar.MINUTE), true).show();
            }, value.get(Calendar.YEAR), value.get(Calendar.MONTH), value.get(Calendar.DAY_OF_MONTH)).show();
        });
    }

    private void suggestEndTime(Calendar startsAt) {
        EditText end = inputs.get("ends_at"); Spinner movie = spinners.get("movie_id");
        if (end == null || movie == null) return;
        int duration = movieDurations.getOrDefault(selectedChoice(movie), 0);
        if (duration < 1) return;
        Calendar value = (Calendar) startsAt.clone(); value.add(Calendar.MINUTE, duration);
        end.setText(formatDateTime(value));
    }

    private static Calendar parseCalendar(String value, String pattern) {
        Calendar result = Calendar.getInstance();
        try { SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US); format.setLenient(false); result.setTime(format.parse(value)); }
        catch (Exception ignored) { }
        return result;
    }

    private static String formatDateTime(Calendar value) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(value.getTime());
    }

    private static void makePickerOnly(EditText input) {
        input.setFocusable(false); input.setCursorVisible(false); input.setLongClickable(true);
    }

    private void addSpinner(String key, String label, List<Choice> data, String selected) {
        addLabel(label); if (data == null) data = new ArrayList<>();
        Spinner spinner = new Spinner(this); spinner.setBackgroundResource(R.drawable.bg_input); spinner.setPadding(dp(10), 0, dp(10), 0);
        bindSpinner(spinner,data,selected); fields.addView(spinner, params(52)); spinners.put(key, spinner);
    }

    private void bindSpinner(Spinner spinner,List<Choice> data,String selected){
        if(data==null)data=new ArrayList<>();
        ArrayAdapter<Choice> adapter = new ArrayAdapter<Choice>(this, android.R.layout.simple_spinner_dropdown_item, data) {
            @Override public View getView(int position, View convert, ViewGroup parent) { return style(super.getView(position, convert, parent)); }
            @Override public View getDropDownView(int position, View convert, ViewGroup parent) { View v=style(super.getDropDownView(position, convert, parent)); v.setBackgroundColor(getColor(R.color.surface_container)); return v; }
            private View style(View v){if(v instanceof TextView){((TextView)v).setTextColor(Color.WHITE);((TextView)v).setTextSize(15);v.setPadding(dp(8),0,dp(8),0);}return v;}
        };
        spinner.setAdapter(adapter);
        for (int i=0;i<data.size();i++) if (data.get(i).value.equals(selected)) { spinner.setSelection(i); break; }
    }

    private void addSwitch(String key, String label, boolean checked) {
        SwitchMaterial sw = new SwitchMaterial(this); sw.setText(label); sw.setTextColor(getColor(R.color.text_primary));
        sw.setTextSize(15); sw.setChecked(checked); sw.setPadding(dp(4), dp(10), 0, dp(4));
        fields.addView(sw, params(0)); switches.put(key, sw);
    }
    private void addLabel(String label) { TextView v=new TextView(this);v.setText(label);v.setTextColor(getColor(R.color.text_secondary));v.setTextSize(13);v.setPadding(dp(2),dp(14),0,dp(6));fields.addView(v); }
    private void addInfo(String info) { TextView v=new TextView(this);v.setText(info);v.setTextColor(getColor(R.color.text_secondary));v.setTextSize(13);v.setBackgroundResource(R.drawable.bg_card);v.setPadding(dp(14),dp(12),dp(14),dp(12));fields.addView(v,params(0)); }
    private LinearLayout.LayoutParams params(int heightDp) { return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightDp == 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(heightDp)); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void setBusy(boolean busy) { findViewById(R.id.progress_admin_editor).setVisibility(busy?View.VISIBLE:View.GONE); findViewById(R.id.btn_admin_editor_save).setEnabled(!busy); }
    private void showError(String message) { Toast.makeText(this, message == null ? "Không thể xử lý yêu cầu." : message, Toast.LENGTH_LONG).show(); }

    private static List<Choice> toChoices(JsonArray rows, String valueKey, String labelKey,
            String parentKey, String filterKey, String filterValue) {
        List<Choice> out=new ArrayList<>();
        for(JsonElement e:rows){
            if(!e.isJsonObject())continue;
            JsonObject o=e.getAsJsonObject();
            if(filterKey!=null&&!filterValue.equalsIgnoreCase(get(o,filterKey)))continue;
            String label=get(o,labelKey);if(parentKey!=null)label += " • " + get(o,parentKey);
            out.add(new Choice(get(o,valueKey),label));
        }
        return out;
    }
    private static List<Choice> toRoomChoices(JsonArray rows){List<Choice> out=new ArrayList<>();for(JsonElement e:rows){if(!e.isJsonObject())continue;JsonObject o=e.getAsJsonObject();if(!"true".equalsIgnoreCase(get(o,"is_active")))continue;out.add(new Choice(get(o,"id"),get(o,"name"),get(o,"cinema_id")));}return out;}
    private static List<Choice> childrenOf(List<Choice> all,String parent){List<Choice> out=new ArrayList<>();if(all!=null)for(Choice c:all)if(c.parentValue.equals(parent))out.add(c);return out;}
    private static String parentOf(List<Choice> all,String value){if(all!=null)for(Choice c:all)if(c.value.equals(value))return c.parentValue;return "";}
    private static String selectedChoice(Spinner spinner){Object o=spinner.getSelectedItem();return o instanceof Choice?((Choice)o).value:"";}
    private static List<Choice> values(String... pairs) { List<Choice> out=new ArrayList<>();for(int i=0;i+1<pairs.length;i+=2)out.add(new Choice(pairs[i],pairs[i+1]));return out; }
    private static String get(JsonObject o,String key){JsonElement e=o.get(key);return e==null||e.isJsonNull()?"":e.getAsString();}
    private String text(String key){return get(item,key);}
    private String valueOr(String key,String fallback){String v=text(key);return v.isEmpty()?fallback:v;}
    private boolean boolOr(String key,boolean fallback){try{return hasValue(item,key)?item.get(key).getAsBoolean():fallback;}catch(Exception e){return fallback;}}
    private static boolean hasValue(JsonObject o,String key){return o.has(key)&&!o.get(key).isJsonNull()&&!o.get(key).getAsString().isEmpty();}
    private static String string(JsonObject o,String key){return get(o,key).trim();}
    private static boolean blank(JsonObject o,String key){return string(o,key).isEmpty();}
    private static int integer(JsonObject o,String key){try{return Integer.parseInt(string(o,key));}catch(Exception e){return 0;}}
    private static long longValue(JsonObject o,String key){try{return Long.parseLong(string(o,key));}catch(Exception e){return 0;}}
    static boolean validSeatRange(int first,int last){return first>0&&last>=first&&last-first<50;}
    private static boolean validIso(String v){return v.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:00[+-]\\d{2}:\\d{2}");}
    private static String displayDate(String value){if(value==null||value.isEmpty())return "";String v=value.replace('T',' ');return v.length()>=16?v.substring(0,16):v;}
    private static boolean isEditable(String e){return "movies".equals(e)||"cinemas".equals(e)||"rooms".equals(e)||"seats".equals(e)||"showtimes".equals(e);}
    private static String entityLabel(String e){switch(e){case"movies":return"phim";case"cinemas":return"cụm rạp";case"rooms":return"phòng chiếu";case"seats":return"ghế";default:return"suất chiếu";}}
    @Override protected void onDestroy(){for(Call<?> call:calls)if(call!=null)call.cancel();super.onDestroy();}

    private static final class Choice {
        final String value, label, parentValue; Choice(String value,String label){this(value,label,"");}Choice(String value,String label,String parentValue){this.value=value;this.label=label;this.parentValue=parentValue==null?"":parentValue;}
        @Override public String toString(){return label;}
    }
}
