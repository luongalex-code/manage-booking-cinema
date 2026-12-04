package com.example.project_final_cinema.ui.admin;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.network.AdminApi;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.repository.AdminRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import retrofit2.Call;

public final class AdminViewModel extends ViewModel {
    private final AdminRepository repository;
    private final MutableLiveData<AdminDashboardStats> dashboard = new MutableLiveData<>();
    private final MutableLiveData<Map<String, String>> reportCinemas = new MutableLiveData<>();
    private final MutableLiveData<List<JsonObject>> items = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<Integer> errorStatus = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> mutationSuccess = new MutableLiveData<>(false);
    private Call<?> active;
    private String entity;
    private AdminDashboardStats.Data reportData;
    private Calendar reportFrom;
    private Calendar reportTo;
    private boolean reportByMonth;
    private String reportCinemaId = "";

    AdminViewModel(AdminRepository repository){this.repository=repository;}
    LiveData<AdminDashboardStats> getDashboard(){return dashboard;}
    LiveData<Map<String, String>> getReportCinemas(){return reportCinemas;}
    public LiveData<List<JsonObject>> getItems(){return items;}
    public LiveData<Boolean> getLoading(){return loading;}
    public LiveData<String> getError(){return error;}
    public LiveData<Integer> getErrorStatus(){return errorStatus;}
    public LiveData<Boolean> getMutationSuccess(){return mutationSuccess;}

    void loadDashboard() {
        cancel();
        start();
        reportData = null;
        dashboard.setValue(null);
        loadReportPart("cinemas", cinemas ->
                loadReportPart("rooms", rooms ->
                loadReportPart("showtimes", showtimes ->
                loadReportPart("bookings", bookings -> {
                    try {
                        reportData = new AdminDashboardStats.Data(cinemas, rooms, showtimes, bookings);
                    } catch (IllegalArgumentException | IllegalStateException error) {
                        loading.setValue(false);
                        fail(0, ApiErrorHandler.invalidJson().getMessage());
                        return;
                    }
                    loading.setValue(false);
                    reportCinemas.setValue(reportData.cinemaNames);
                    publishReport();
                }))));
    }

    private void loadReportPart(String kind, Consumer<JsonArray> onLoaded) {
        active = repository.list(kind, result -> {
            if (result.isSuccess()) {
                onLoaded.accept(result.getData());
            } else {
                loading.setValue(false);
                fail(result.getHttpStatus(), result.getMessage());
            }
        });
    }

    void filterDashboard(Calendar from, Calendar to, boolean byMonth, String cinemaId) {
        reportFrom = (Calendar) from.clone();
        reportTo = (Calendar) to.clone();
        reportByMonth = byMonth;
        reportCinemaId = cinemaId;
        publishReport();
    }

    private void publishReport() {
        if (reportData == null || reportFrom == null) return;
        try {
            dashboard.setValue(AdminDashboardStats.calculate(reportData, reportFrom, reportTo,
                    reportByMonth, reportCinemaId));
        } catch (IllegalArgumentException | IllegalStateException | NullPointerException error) {
            dashboard.setValue(null);
            fail(0, ApiErrorHandler.invalidJson().getMessage());
        }
    }
    public void load(String entity){this.entity=entity;cancel();start();active=repository.list(entity,r->{loading.setValue(false);if(r.isSuccess()){ArrayList<JsonObject> list=new ArrayList<>();for(JsonElement e:r.getData())if(e.isJsonObject())list.add(e.getAsJsonObject());items.setValue(list);}else fail(r.getHttpStatus(),r.getMessage());});}
    public void save(String entity,JsonObject payload){start();active=repository.save(entity,payload,r->{loading.setValue(false);if(r.isSuccess()){mutationSuccess.setValue(true);load(entity);}else fail(r.getHttpStatus(),r.getMessage());});}
    public void archive(String id){if(entity==null)return;start();active=repository.archive(entity,id,r->{loading.setValue(false);if(r.isSuccess()){mutationSuccess.setValue(true);load(entity);}else fail(r.getHttpStatus(),r.getMessage());});}
    public void cancelBooking(String id){start();active=repository.cancelBooking(id,r->{loading.setValue(false);if(r.isSuccess()){mutationSuccess.setValue(true);load("bookings");}else fail(r.getHttpStatus(),r.getMessage());});}
    private void start(){loading.setValue(true);error.setValue(null);errorStatus.setValue(0);}
    private void fail(int status,String message){errorStatus.setValue(status);error.setValue(message);}
    private void cancel(){if(active!=null){active.cancel();active=null;}}
    @Override protected void onCleared(){cancel();}

    public static final class Factory implements ViewModelProvider.Factory{
        private final Context context; public Factory(Context context){this.context=context.getApplicationContext();}
        @NonNull @Override public <T extends ViewModel>T create(@NonNull Class<T> cls){ApiClient.initialize(context);return cls.cast(new AdminViewModel(new AdminRepository(ApiClient.createService(AdminApi.class))));}
    }
}
