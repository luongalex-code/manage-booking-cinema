package com.example.project_final_cinema.ui.admin;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.network.AdminApi;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.repository.AdminRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import retrofit2.Call;

public final class AdminViewModel extends ViewModel {
    private final AdminRepository repository;
    private final MutableLiveData<JsonObject> dashboard = new MutableLiveData<>();
    private final MutableLiveData<List<JsonObject>> items = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<Integer> errorStatus = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> mutationSuccess = new MutableLiveData<>(false);
    private Call<?> active;
    private String entity;

    AdminViewModel(AdminRepository repository){this.repository=repository;}
    public LiveData<JsonObject> getDashboard(){return dashboard;}
    public LiveData<List<JsonObject>> getItems(){return items;}
    public LiveData<Boolean> getLoading(){return loading;}
    public LiveData<String> getError(){return error;}
    public LiveData<Integer> getErrorStatus(){return errorStatus;}
    public LiveData<Boolean> getMutationSuccess(){return mutationSuccess;}

    public void loadDashboard(){cancel();start();active=repository.dashboard(r->{loading.setValue(false);if(r.isSuccess())dashboard.setValue(r.getData());else fail(r.getHttpStatus(),r.getMessage());});}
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
