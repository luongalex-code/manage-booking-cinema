package com.example.project_final_cinema.data;

public interface RepositoryCallback<T> {
    void onResult(ApiResult<T> result);
}
