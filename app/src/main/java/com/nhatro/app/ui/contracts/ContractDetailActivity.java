package com.nhatro.app.ui.contracts;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import com.nhatro.app.R;
import com.nhatro.app.data.model.Contract;
import com.nhatro.app.data.model.Tenant;
import com.nhatro.app.databinding.ActivityContractDetailBinding;
import com.nhatro.app.ui.base.BaseActivity;
import com.nhatro.app.utils.CurrencyUtils;
import com.nhatro.app.utils.DateUtils;
import com.nhatro.app.viewmodel.ContractViewModel;
import com.nhatro.app.viewmodel.TenantViewModel;
import java.util.ArrayList;
import java.util.List;

public class ContractDetailActivity extends BaseActivity {
    private ActivityContractDetailBinding binding;
    private ContractViewModel viewModel;
    private TenantViewModel tenantViewModel;
    private Long contractId;
    private Contract contract;
    private boolean addingRoommate = false;
    private int contractLoadVersion = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityContractDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(ContractViewModel.class);
        tenantViewModel = new ViewModelProvider(this).get(TenantViewModel.class);

        binding.toolbar.setNavigationOnClickListener(v -> finish());

        contractId = getIntent().getLongExtra("contract_id", -1);
        if (contractId == -1) {
            finish();
            return;
        }

        loadContract();

        binding.btnContractStatement.setOnClickListener(v -> openContractStatement(false));
        binding.btnContractPrint.setOnClickListener(v -> openContractStatement(true));
        android.graphics.drawable.Drawable printIcon=ContextCompat.getDrawable(this,R.drawable.ic_print);
        if(printIcon!=null){printIcon=printIcon.mutate();printIcon.setTint(android.graphics.Color.WHITE);}
        binding.toolbar.getMenu().add("In bảng đối chiếu").setIcon(printIcon).setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        binding.toolbar.setOnMenuItemClickListener(item -> { openContractStatement(true); return true; });
        binding.btnAddRoommate.setOnClickListener(v -> showAddRoommateDialog());
        binding.btnExtendContract.setOnClickListener(v -> showExtendContractDialog());
        binding.btnEndContract.setOnClickListener(v -> confirmEndContract());
    }

    private void loadContract() {
        int version = ++contractLoadVersion;
        viewModel.getContractById(contractId).observe(this, resource -> {
            if (version != contractLoadVersion || isFinishing()) return;
            if (resource != null && resource.isSuccess() && resource.getData() != null) {
                contract = resource.getData();
                displayContract();
                displayAdditionalProfile();
                loadPaymentPreview();
            }
        });
    }

    private void displayContract() {
        binding.btnAddRoommate.setEnabled(contract.isActive() && !addingRoommate);
        binding.tvDetailRoom.setText("Phòng " + contract.getRoomCode());
        binding.tvDetailTenant.setText("Đại diện: " + contract.getTenantName() + " (" + contract.getTenantPhone() + ")");
        binding.tvDetailIdCard.setText("CCCD: " + contract.getTenantIdCard() + " • Quê quán: " + (contract.getTenantHometown() != null ? contract.getTenantHometown() : "---"));

        binding.tvDetailDates.setText("Thời hạn: " + DateUtils.formatDateVN(contract.getStartDate()) + " -> " +
                (contract.getEndDate() != null ? DateUtils.formatDateVN(contract.getEndDate()) : "Không thời hạn"));
        binding.tvDetailRentPrice.setText("Giá thuê theo HĐ: " + CurrencyUtils.formatVND(contract.getRentPrice()) + " / tháng");
        binding.tvDetailDeposit.setText("Tiền cọc theo hợp đồng: " + CurrencyUtils.formatVND(contract.getDeposit()));

        if (contract.isActive()) {
            binding.tvDetailStatus.setText("Hiệu lực");
            binding.tvDetailStatus.setBackgroundResource(R.drawable.bg_badge_available);
            binding.tvDetailStatus.setTextColor(ContextCompat.getColor(this, R.color.status_available_text));
            binding.btnEndContract.setEnabled(true);
            binding.btnExtendContract.setEnabled(true);

            if (contract.isExpired()) {
                int daysPast = Math.abs(contract.calculateDaysRemaining());
                binding.cardDetailExpiryAlert.setVisibility(View.VISIBLE);
                binding.tvDetailExpiryText.setText("Hợp đồng này đã quá hạn " + daysPast + " ngày! Hãy liên hệ khách thuê để gia hạn hoặc thanh lý phòng.");
            } else if (contract.isExpiringSoon()) {
                int daysLeft = contract.calculateDaysRemaining();
                binding.cardDetailExpiryAlert.setVisibility(View.VISIBLE);
                binding.tvDetailExpiryText.setText("Hợp đồng này sắp hết hạn (còn " + daysLeft + " ngày)! Hãy trao đổi với khách thuê để tiến hành gia hạn.");
            } else {
                binding.cardDetailExpiryAlert.setVisibility(View.GONE);
            }
        } else {
            binding.tvDetailStatus.setText("Đã kết thúc");
            binding.tvDetailStatus.setBackgroundResource(R.drawable.bg_badge_maintenance);
            binding.tvDetailStatus.setTextColor(ContextCompat.getColor(this, R.color.status_maintenance_text));
            binding.cardDetailExpiryAlert.setVisibility(View.GONE);
            binding.btnEndContract.setEnabled(false);
            binding.btnEndContract.setText("Hợp đồng đã kết thúc");
            binding.btnExtendContract.setText("Tái ký / Gia hạn lại hợp đồng");
        }

        if (contract.getRoommates() != null && !contract.getRoommates().isEmpty()) {
            StringBuilder sb = new StringBuilder("Phòng hiện có " + (1 + contract.getRoommates().size()) + " người.\n\n");
            for (Tenant t : contract.getRoommates()) {
                sb.append("• ").append(t.getFullName()).append(" (SĐT: ").append(t.getPhone() == null || t.getPhone().trim().isEmpty() ? "Chưa có" : t.getPhone()).append(", CCCD: ").append(t.getIdCard() == null || t.getIdCard().trim().isEmpty() ? "Chưa có" : t.getIdCard()).append(")\n");
            }
            binding.tvRoommateList.setText(sb.toString().trim());
        } else {
            binding.tvRoommateList.setText("Khách hiện đang ở một mình.");
        }
    }

    private String known(String value) {return value==null||value.trim().isEmpty()?"Chưa cập nhật":value;}

    private void displayAdditionalProfile() {
        binding.toolbar.setTitle("Hồ sơ hợp đồng");
        binding.toolbar.setSubtitle("Hợp đồng #"+contractId);
        binding.toolbar.setSubtitleTextColor(ContextCompat.getColor(this,R.color.text_white));
        StringBuilder info=new StringBuilder("Hợp đồng #"+contractId+"\nChủ trọ: "+known(contract.getOwnerName())+"\nLiên hệ: "+known(contract.getOwnerPhone())+" · "+known(contract.getOwnerEmail()));
        info.append("\n\nTầng ").append(contract.getFloor()).append(" · Diện tích ").append(contract.getArea()).append(" m²");
        info.append("\nGiá niêm yết phòng hiện tại: ").append(CurrencyUtils.formatVND(contract.getStandardPrice())).append("/tháng");
        info.append("\nNgày sinh khách đứng tên: ").append(com.nhatro.app.utils.ContractStatementHtml.date(contract.getTenantBirthDate()));
        info.append("\nGhi chú phòng: ").append(known(contract.getRoomNote()));
        binding.tvContractExtraInfo.setText(info.toString());
        StringBuilder prices=new StringBuilder();
        if(contract.getServices()!=null)for(com.nhatro.app.data.model.ServiceItem service:contract.getServices()){
            if(prices.length()>0)prices.append("\n");
            prices.append("• ").append(service.getName()).append(": ").append(CurrencyUtils.formatVND(service.getUnitPrice())).append("/").append(service.getUnit());
        }
        binding.tvContractServices.setText(prices.length()==0?"Chưa có bảng giá dịch vụ":prices.toString());
    }

    private void openContractStatement(boolean print) {
        android.content.Intent intent=new android.content.Intent(this,ContractStatementActivity.class);
        intent.putExtra("contract_id",contractId.longValue());intent.putExtra("print_statement",print);startActivity(intent);
    }

    private void loadPaymentPreview() {
        int version=contractLoadVersion;
        binding.tvContractPaymentSummary.setText("Đang tải dữ liệu thanh toán...");
        viewModel.getContractStatement(contractId,null,null).observe(this,result->{
            if(version!=contractLoadVersion||result==null||result.isLoading()||isFinishing())return;
            if(result.isSuccess()&&result.getData()!=null){
                com.nhatro.app.data.model.ContractStatement report=result.getData();
                StringBuilder summary=new StringBuilder("Kỳ "+com.nhatro.app.data.model.ContractStatement.monthLabel(report.from_month)+" – "+com.nhatro.app.data.model.ContractStatement.monthLabel(report.to_month));
                summary.append("\nĐã thu: ").append(com.nhatro.app.utils.ContractStatementHtml.money(report.totals.paid));
                summary.append("\nCòn thiếu: ").append(com.nhatro.app.utils.ContractStatementHtml.money(report.totals.remaining));
                if(report.totals.invoice_count==0)summary.append("\nChưa có hóa đơn cho hợp đồng này.");
                else if(report.rows!=null){
                    summary.append("\n\nCác kỳ gần đây:");
                    for(int i=Math.max(0,report.rows.size()-3);i<report.rows.size();i++){
                        com.nhatro.app.data.model.ContractStatement.Row row=report.rows.get(i);
                        summary.append("\n• ").append(com.nhatro.app.data.model.ContractStatement.monthLabel(row.period)).append(" · ").append(com.nhatro.app.data.model.ContractStatement.statusLabel(row.status));
                    }
                }
                binding.tvContractPaymentSummary.setText(summary.toString());
            }else binding.tvContractPaymentSummary.setText("Chưa tải được thanh toán. Chọn xem bảng để thử lại.");
        });
    }

    @Override protected void onResume(){super.onResume();if(contract!=null)loadContract();}


    private void showExtendContractDialog() {
        if (contract == null) return;

        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(50, 40, 50, 20);

        TextView tvPrompt = new TextView(this);
        tvPrompt.setText("Nhập ngày kết thúc mới và giá thuê (nếu có thay đổi):");
        tvPrompt.setTextSize(13);
        tvPrompt.setPadding(0, 0, 0, 16);
        tvPrompt.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        layout.addView(tvPrompt);

        com.google.android.material.textfield.TextInputLayout tilDate = new com.google.android.material.textfield.TextInputLayout(this);
        tilDate.setHint("Ngày kết thúc mới (YYYY-MM-DD)");
        com.google.android.material.textfield.TextInputEditText etDate = new com.google.android.material.textfield.TextInputEditText(this);
        String defaultNextDate = DateUtils.addMonths(contract.getEndDate(), 6);
        etDate.setText(defaultNextDate);
        tilDate.addView(etDate);
        layout.addView(tilDate);

        com.google.android.material.textfield.TextInputLayout tilPrice = new com.google.android.material.textfield.TextInputLayout(this);
        tilPrice.setHint("Giá thuê mới (VNĐ)");
        tilPrice.setPadding(0, 16, 0, 0);
        com.google.android.material.textfield.TextInputEditText etPrice = new com.google.android.material.textfield.TextInputEditText(this);
        etPrice.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        etPrice.setText(String.valueOf(contract.getRentPrice()));
        tilPrice.addView(etPrice);
        layout.addView(tilPrice);

        new AlertDialog.Builder(this)
                .setTitle("Gia hạn hợp đồng phòng " + contract.getRoomCode())
                .setView(layout)
                .setPositiveButton("Xác nhận gia hạn", (dialog, which) -> {
                    String newDate = etDate.getText() != null ? etDate.getText().toString().trim() : "";
                    String priceStr = etPrice.getText() != null ? etPrice.getText().toString().trim() : "";
                    Long newPrice = priceStr.isEmpty() ? null : Long.parseLong(priceStr);

                    if (newDate.isEmpty()) {
                        Toast.makeText(this, "Vui lòng nhập ngày kết thúc mới", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    viewModel.extendContract(contractId, newDate, newPrice).observe(this, resource -> {
                        if (resource != null && resource.isSuccess()) {
                            Toast.makeText(this, "Đã gia hạn hợp đồng thành công!", Toast.LENGTH_SHORT).show();
                            loadContract();
                        } else if (resource != null && resource.isError()) {
                            Toast.makeText(this, resource.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showAddRoommateDialog() {
        if (contract == null || !contract.isActive() || addingRoommate) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Thêm người ở cùng")
                .setItems(new String[]{"Chọn khách đã có trong hệ thống", "Nhập thông tin khách mới"}, (dialog, which) -> {
                    if (which == 0) showExistingRoommateDialog(); else showNewRoommateDialog();
                }).setNegativeButton("Hủy", null).show();
    }

    private void showExistingRoommateDialog() {
        tenantViewModel.refresh();
        androidx.lifecycle.LiveData<com.nhatro.app.data.repository.Resource<List<Tenant>>> source = tenantViewModel.getTenants();
        source.observe(this, new androidx.lifecycle.Observer<com.nhatro.app.data.repository.Resource<List<Tenant>>>() {
            @Override public void onChanged(com.nhatro.app.data.repository.Resource<List<Tenant>> resource) {
                if (resource == null || resource.isLoading()) return;
                source.removeObserver(this);
                if (resource.isError()) { Toast.makeText(ContractDetailActivity.this, resource.getMessage(), Toast.LENGTH_LONG).show(); return; }
                List<Tenant> candidates = new ArrayList<>();
                List<String> names = new ArrayList<>();
                if (resource.getData() != null) for (Tenant tenant : resource.getData()) {
                    if (tenant.getId().equals(contract.getTenantId())) continue;
                    boolean existing = false;
                    if (contract.getRoommates() != null) for (Tenant roommate : contract.getRoommates()) {
                        if (tenant.getId().equals(roommate.getId())) { existing = true; break; }
                    }
                    if (!existing) { candidates.add(tenant); names.add(tenant.getFullName() + " · " + (tenant.getPhone() == null ? "Chưa có SĐT" : tenant.getPhone())); }
                }
                if (candidates.isEmpty()) {
                    new AlertDialog.Builder(ContractDetailActivity.this).setTitle("Chưa có khách phù hợp")
                            .setMessage("Người đại diện và người đã ở trong phòng không được thêm trùng. Bạn có thể nhập khách mới.")
                            .setPositiveButton("Nhập khách mới", (d, w) -> showNewRoommateDialog()).setNegativeButton("Đóng", null).show();
                    return;
                }
                final int[] selected = {0};
                AlertDialog picker = new com.google.android.material.dialog.MaterialAlertDialogBuilder(ContractDetailActivity.this)
                        .setTitle("Chọn người ở cùng").setSingleChoiceItems(names.toArray(new String[0]), 0, (d, which) -> selected[0] = which)
                        .setPositiveButton("Thêm vào phòng", null).setNegativeButton("Hủy", null).create();
                picker.setOnShowListener(d -> picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v ->
                        submitRoommateChange(viewModel.addRoommate(contractId, candidates.get(selected[0]).getId()), picker)));
                picker.show();
            }
        });
    }

    private com.google.android.material.textfield.TextInputEditText roommateInput(android.widget.LinearLayout parent, String hint, int inputType, int maxLength) {
        com.google.android.material.textfield.TextInputLayout container = new com.google.android.material.textfield.TextInputLayout(this);
        container.setHint(hint);
        android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(-1, -2);
        params.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
        parent.addView(container, params);
        com.google.android.material.textfield.TextInputEditText input = new com.google.android.material.textfield.TextInputEditText(this);
        input.setInputType(inputType);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(maxLength)});
        container.addView(input);
        return input;
    }

    private String inputValue(android.widget.EditText input) { return input.getText() == null ? "" : input.getText().toString().trim(); }

    private void showNewRoommateDialog() {
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        form.setPadding(padding, 0, padding, padding);
        scroll.addView(form);
        TextView info = new TextView(this);
        info.setText("Tạo hồ sơ khách và thêm ngay vào phòng " + contract.getRoomCode() + ". Số người tính phí dịch vụ sẽ tăng sau khi lưu.");
        form.addView(info);
        com.google.android.material.textfield.TextInputEditText name = roommateInput(form, "Họ và tên (*)", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS, 100);
        com.google.android.material.textfield.TextInputEditText phone = roommateInput(form, "Số điện thoại (không bắt buộc)", android.text.InputType.TYPE_CLASS_PHONE, 12);
        com.google.android.material.textfield.TextInputEditText idCard = roommateInput(form, "CCCD/CMND (không bắt buộc)", android.text.InputType.TYPE_CLASS_NUMBER, 12);
        com.google.android.material.textfield.TextInputEditText hometown = roommateInput(form, "Quê quán (không bắt buộc)", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 255);
        AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Thêm khách mới ở cùng").setView(scroll)
                .setPositiveButton("Lưu và thêm vào phòng", null).setNegativeButton("Hủy", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (inputValue(name).isEmpty()) { name.setError("Vui lòng nhập họ tên"); name.requestFocus(); return; }
            if (!inputValue(phone).isEmpty() && !inputValue(phone).matches("0\\d{9}|\\+84\\d{9}")) { phone.setError("Số điện thoại không hợp lệ"); phone.requestFocus(); return; }
            if (!inputValue(idCard).isEmpty() && !inputValue(idCard).matches("\\d{9}|\\d{12}")) { idCard.setError("Nhập 9 hoặc 12 chữ số"); idCard.requestFocus(); return; }
            java.util.Map<String,Object> profile = new java.util.HashMap<>();
            profile.put("full_name", inputValue(name)); profile.put("phone", inputValue(phone));
            profile.put("id_card", inputValue(idCard)); profile.put("hometown", inputValue(hometown));
            submitRoommateChange(viewModel.addNewRoommate(contractId, profile), dialog);
        }));
        dialog.show();
    }

    private void submitRoommateChange(androidx.lifecycle.LiveData<com.nhatro.app.data.repository.Resource<Void>> request, AlertDialog dialog) {
        if (addingRoommate) return;
        addingRoommate = true;
        binding.btnAddRoommate.setEnabled(false);
        dialog.setCancelable(false);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
        request.observe(this, new androidx.lifecycle.Observer<com.nhatro.app.data.repository.Resource<Void>>() {
            @Override public void onChanged(com.nhatro.app.data.repository.Resource<Void> resource) {
                if (resource == null || resource.isLoading()) return;
                request.removeObserver(this);
                addingRoommate = false;
                binding.btnAddRoommate.setEnabled(contract != null && contract.isActive());
                if (resource.isSuccess()) {
                    dialog.dismiss();
                    Toast.makeText(ContractDetailActivity.this, "Đã thêm người ở cùng", Toast.LENGTH_SHORT).show();
                    loadContract();
                    tenantViewModel.refresh();
                } else {
                    dialog.setCancelable(true);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                    Toast.makeText(ContractDetailActivity.this, resource.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }


    private void confirmEndContract() {
        new AlertDialog.Builder(this)
                .setTitle("Kết thúc hợp đồng")
                .setMessage("Bạn có chắc chắn muốn thanh lý và kết thúc hợp đồng này không? Phòng sẽ được chuyển về trạng thái 'Còn trống'.")
                .setPositiveButton("Kết thúc", (dialog, which) -> {
                    viewModel.endContract(contractId).observe(this, resource -> {
                        if (resource != null && resource.isSuccess()) {
                            Toast.makeText(this, "Hợp đồng đã kết thúc thành công!", Toast.LENGTH_SHORT).show();
                            loadContract();
                        } else if (resource != null && resource.isError()) {
                            Toast.makeText(this, resource.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton("Hủy", null)
                .show();
    }
}
