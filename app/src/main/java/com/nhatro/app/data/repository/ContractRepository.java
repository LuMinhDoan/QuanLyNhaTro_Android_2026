package com.nhatro.app.data.repository;

import android.content.Context;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.nhatro.app.data.api.ApiClient;
import com.nhatro.app.data.api.ApiService;
import com.nhatro.app.data.model.ApiResponse;
import com.nhatro.app.data.model.Contract;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ContractRepository {
    private final ApiService apiService;

    public ContractRepository(Context context) {
        this.apiService = ApiClient.getApiService(context);
    }

    public LiveData<Resource<List<Contract>>> getContracts(String status, Long roomId, Long tenantId) {
        return getContracts(status, roomId, tenantId, null);
    }

    public LiveData<Resource<List<Contract>>> getContracts(String status, Long roomId, Long tenantId, Boolean expiring) {
        MutableLiveData<Resource<List<Contract>>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        apiService.getContracts(status, roomId, tenantId, expiring).enqueue(new Callback<ApiResponse<List<Contract>>>() {
            @Override
            public void onResponse(Call<ApiResponse<List<Contract>>> call, Response<ApiResponse<List<Contract>>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    result.setValue(Resource.success(response.body().getData()));
                } else {
                    result.setValue(Resource.error(response.body() != null ? response.body().getMessage() : "Lỗi tải hợp đồng"));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<List<Contract>>> call, Throwable t) {
                result.setValue(Resource.error("Lỗi kết nối: " + t.getMessage()));
            }
        });

        return result;
    }

    public LiveData<Resource<com.nhatro.app.data.model.ContractStatement>> getContractStatement(Long id, String from, String to) {
        MutableLiveData<Resource<com.nhatro.app.data.model.ContractStatement>> result=new MutableLiveData<>();
        result.setValue(Resource.loading());
        apiService.getContractStatement(id,from,to).enqueue(new Callback<ApiResponse<com.nhatro.app.data.model.ContractStatement>>() {
            @Override public void onResponse(Call<ApiResponse<com.nhatro.app.data.model.ContractStatement>> call, Response<ApiResponse<com.nhatro.app.data.model.ContractStatement>> response) {
                if(response.isSuccessful()&&response.body()!=null&&response.body().isSuccess())result.setValue(Resource.success(response.body().getData()));
                else {
                    String message="Không tải được bảng đối chiếu thanh toán";
                    try {if(response.errorBody()!=null)message=new org.json.JSONObject(response.errorBody().string()).optString("message",message);}catch(Exception ignored){}
                    result.setValue(Resource.error(message));
                }
            }
            @Override public void onFailure(Call<ApiResponse<com.nhatro.app.data.model.ContractStatement>> call, Throwable error){result.setValue(Resource.error("Không kết nối được máy chủ để tải thanh toán"));}
        });
        return result;
    }

    public LiveData<Resource<Contract>> getContractById(Long id) {
        MutableLiveData<Resource<Contract>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        apiService.getContractById(id).enqueue(new Callback<ApiResponse<Contract>>() {
            @Override
            public void onResponse(Call<ApiResponse<Contract>> call, Response<ApiResponse<Contract>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    result.setValue(Resource.success(response.body().getData()));
                } else {
                    result.setValue(Resource.error("Không tìm thấy hợp đồng"));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Contract>> call, Throwable t) {
                result.setValue(Resource.error("Lỗi kết nối: " + t.getMessage()));
            }
        });

        return result;
    }

    public LiveData<Resource<Contract>> createContract(Long roomId, Long tenantId, String startDate, String endDate, Long deposit, Long rentPrice, List<Long> roommateIds) {
        return createContract(roomId, tenantId, startDate, endDate, deposit, rentPrice, roommateIds, false);
    }

    public LiveData<Resource<Contract>> createContract(Long roomId, Long tenantId, String startDate, String endDate, Long deposit, Long rentPrice, List<Long> roommateIds, boolean forceTerminateExisting) {
        MutableLiveData<Resource<Contract>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        Map<String, Object> body = new HashMap<>();
        body.put("room_id", roomId);
        body.put("tenant_id", tenantId);
        body.put("start_date", startDate);
        body.put("end_date", endDate);
        body.put("deposit", deposit);
        body.put("rent_price", rentPrice);
        body.put("force_terminate_existing", forceTerminateExisting);
        if (roommateIds != null) {
            body.put("roommate_ids", roommateIds);
        }

        apiService.createContract(body).enqueue(new Callback<ApiResponse<Contract>>() {
            @Override
            public void onResponse(Call<ApiResponse<Contract>> call, Response<ApiResponse<Contract>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    result.setValue(Resource.success(response.body().getData()));
                } else {
                    String msg = "Lỗi lập hợp đồng";
                    if (response.body() != null && response.body().getMessage() != null) {
                        msg = response.body().getMessage();
                    } else if (response.errorBody() != null) {
                        try {
                            String errStr = response.errorBody().string();
                            org.json.JSONObject obj = new org.json.JSONObject(errStr);
                            if (obj.has("message")) {
                                msg = obj.getString("message");
                            }
                        } catch (Exception ignored) {}
                    }
                    result.setValue(Resource.error(msg));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Contract>> call, Throwable t) {
                result.setValue(Resource.error("Lỗi kết nối: " + t.getMessage()));
            }
        });

        return result;
    }

    public LiveData<Resource<Contract>> endContract(Long id) {
        MutableLiveData<Resource<Contract>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        apiService.endContract(id).enqueue(new Callback<ApiResponse<Contract>>() {
            @Override
            public void onResponse(Call<ApiResponse<Contract>> call, Response<ApiResponse<Contract>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    result.setValue(Resource.success(response.body().getData()));
                } else {
                    result.setValue(Resource.error(response.body() != null ? response.body().getMessage() : "Lỗi kết thúc hợp đồng"));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Contract>> call, Throwable t) {
                result.setValue(Resource.error("Lỗi kết nối: " + t.getMessage()));
            }
        });

        return result;
    }

    public LiveData<Resource<Void>> addRoommate(Long contractId, Long tenantId) {
        Map<String,Object> body = new HashMap<>();
        body.put("tenant_id", tenantId);
        return submitRoommate(contractId, body);
    }

    public LiveData<Resource<Void>> addNewRoommate(Long contractId, Map<String,Object> profile) {
        Map<String,Object> body = new HashMap<>();
        body.put("new_tenant", profile);
        return submitRoommate(contractId, body);
    }

    private LiveData<Resource<Void>> submitRoommate(Long contractId, Map<String,Object> body) {
        MutableLiveData<Resource<Void>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());
        apiService.addRoommate(contractId, body).enqueue(new Callback<ApiResponse<Void>>() {
            @Override public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    result.setValue(Resource.success(null));
                } else {
                    String message = "Không thể thêm người ở cùng";
                    try {
                        if (response.errorBody() != null) message = new org.json.JSONObject(response.errorBody().string()).optString("message", message);
                        else if (response.body() != null && response.body().getMessage() != null) message = response.body().getMessage();
                    } catch (Exception ignored) {}
                    result.setValue(Resource.error(message));
                }
            }
            @Override public void onFailure(Call<ApiResponse<Void>> call, Throwable t) {
                result.setValue(Resource.error("Không kết nối được máy chủ để thêm người ở cùng"));
            }
        });
        return result;
    }


    public LiveData<Resource<Contract>> extendContract(Long id, String newEndDate, Long rentPrice) {
        MutableLiveData<Resource<Contract>> result = new MutableLiveData<>();
        result.setValue(Resource.loading());

        Map<String, Object> body = new HashMap<>();
        body.put("new_end_date", newEndDate);
        if (rentPrice != null) {
            body.put("rent_price", rentPrice);
        }

        apiService.extendContract(id, body).enqueue(new Callback<ApiResponse<Contract>>() {
            @Override
            public void onResponse(Call<ApiResponse<Contract>> call, Response<ApiResponse<Contract>> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    result.setValue(Resource.success(response.body().getData()));
                } else {
                    result.setValue(Resource.error(response.body() != null ? response.body().getMessage() : "Lỗi gia hạn hợp đồng"));
                }
            }

            @Override
            public void onFailure(Call<ApiResponse<Contract>> call, Throwable t) {
                result.setValue(Resource.error("Lỗi kết nối: " + t.getMessage()));
            }
        });

        return result;
    }
}
