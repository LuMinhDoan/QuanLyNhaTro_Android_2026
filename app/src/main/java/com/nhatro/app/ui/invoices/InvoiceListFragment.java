package com.nhatro.app.ui.invoices;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.nhatro.app.R;
import com.nhatro.app.databinding.FragmentInvoiceListBinding;
import com.nhatro.app.ui.adapters.InvoiceAdapter;
import com.nhatro.app.viewmodel.InvoiceViewModel;

public class InvoiceListFragment extends Fragment {
    private FragmentInvoiceListBinding binding;
    private InvoiceViewModel viewModel;
    private com.nhatro.app.viewmodel.PaymentViewModel paymentViewModel;
    private InvoiceAdapter adapter;
    private String currentStatusFilter = null;
    private Integer selectedMonth, selectedYear;
    private android.content.SharedPreferences filterPrefs;
    private String periodPrefKey;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentInvoiceListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(InvoiceViewModel.class);
        paymentViewModel = new ViewModelProvider(this).get(com.nhatro.app.viewmodel.PaymentViewModel.class);

        initializePeriodFilter(savedInstanceState);
        setupRecyclerView();
        setupFilters();
        applyInvoiceFilters();
        observeInvoices();

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.refresh());

        binding.fabCreateInvoice.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CreateInvoiceActivity.class))
        );
    }

    private void setupRecyclerView() {
        adapter = new InvoiceAdapter();
        adapter.setOnInvoiceClickListener(invoice -> {
            Intent intent = new Intent(requireContext(), InvoiceDetailActivity.class);
            intent.putExtra("invoice_id", invoice.getId());
            startActivity(intent);
        });
        adapter.setOnInvoiceShareListener(invoice -> {
            com.nhatro.app.utils.InvoiceExportHelper.shareInvoice(requireContext(), invoice);
        });
        adapter.setOnInvoiceCallListener(invoice -> {
            if (invoice.getTenantPhone() != null && !invoice.getTenantPhone().trim().isEmpty()) {
                Intent callIntent = new Intent(Intent.ACTION_DIAL);
                callIntent.setData(android.net.Uri.parse("tel:" + invoice.getTenantPhone().trim()));
                startActivity(callIntent);
            } else {
                Toast.makeText(requireContext(), "Khách thuê chưa có số điện thoại", Toast.LENGTH_SHORT).show();
            }
        });
        adapter.setOnInvoiceCollectListener(this::showQuickCollectDialog);

        binding.rvInvoices.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvInvoices.setAdapter(adapter);
    }

    private void showQuickCollectDialog(com.nhatro.app.data.model.Invoice invoice) {
        if (invoice == null) return;

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_payment, null);
        com.google.android.material.textfield.TextInputEditText etAmount = dialogView.findViewById(R.id.etPaymentAmount);
        android.widget.RadioButton rbTransfer = dialogView.findViewById(R.id.rbTransfer);
        etAmount.setText(String.valueOf(invoice.getRemainingAmount()));

        androidx.appcompat.app.AlertDialog dialog = new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Thu tiền - Phòng " + invoice.getRoomCode())
                .setView(dialogView)
                .setPositiveButton("Ghi nhận", (dialogInterface, which) -> {
                    String amountStr = etAmount.getText() != null ? etAmount.getText().toString().trim() : "0";
                    long amount = amountStr.isEmpty() ? 0 : Long.parseLong(amountStr);
                    if (amount <= 0) {
                        Toast.makeText(requireContext(), "Số tiền thanh toán phải lớn hơn 0", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String method = rbTransfer.isChecked() ? "TRANSFER" : "CASH";
                    com.nhatro.app.data.model.Payment payment = new com.nhatro.app.data.model.Payment(invoice.getId(), amount, method, null);
                    paymentViewModel.createPayment(payment).observe(getViewLifecycleOwner(), resource -> {
                        if (resource != null && resource.isSuccess()) {
                            Toast.makeText(requireContext(), "Ghi nhận thanh toán thành công!", Toast.LENGTH_SHORT).show();
                            viewModel.refresh();
                        } else if (resource != null && resource.isError()) {
                            Toast.makeText(requireContext(), resource.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton("Hủy", null)
                .create();
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            int width = (int) (requireContext().getResources().getDisplayMetrics().widthPixels * 0.9f);
            window.setLayout(width, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void setupFilters() {
        binding.chipGroupInvoiceStatus.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int checkedId = checkedIds.get(0);
            if (checkedId == R.id.chipAllInvoices) {
                currentStatusFilter = null;
            } else if (checkedId == R.id.chipUnpaid) {
                currentStatusFilter = "UNPAID";
            } else if (checkedId == R.id.chipPartial) {
                currentStatusFilter = "PARTIAL";
            } else if (checkedId == R.id.chipPaid) {
                currentStatusFilter = "PAID";
            }
            applyInvoiceFilters();
        });

        int checked="UNPAID".equals(currentStatusFilter)?R.id.chipUnpaid:"PAID".equals(currentStatusFilter)?R.id.chipPaid:"PARTIAL".equals(currentStatusFilter)?R.id.chipPartial:R.id.chipAllInvoices;
        binding.chipGroupInvoiceStatus.check(checked);
    }
    private void initializePeriodFilter(Bundle saved) {
        filterPrefs=requireContext().getSharedPreferences(com.nhatro.app.utils.Constants.PREF_NAME, android.content.Context.MODE_PRIVATE);
        String email=filterPrefs.getString(com.nhatro.app.utils.Constants.KEY_USER_EMAIL, "");
        periodPrefKey="invoice_list_period_"+email+"_"+com.nhatro.app.utils.SharedPrefsHelper.getInstance(requireContext()).getServerUrl();
        String stored=filterPrefs.getString(periodPrefKey, "");
        if(saved!=null){
            currentStatusFilter=saved.getString("invoice_status");
            if(saved.containsKey("invoice_month")){selectedMonth=saved.getInt("invoice_month");selectedYear=saved.getInt("invoice_year");}
        }else{
            if(stored!=null&&stored.matches("[0-9]{4}-(0[1-9]|1[0-2])")){
                selectedYear=Integer.parseInt(stored.substring(0,4));selectedMonth=Integer.parseInt(stored.substring(5));
                if(selectedYear<1){selectedMonth=null;selectedYear=null;}
            }
            if(getArguments()!=null)currentStatusFilter=getArguments().getString("status_filter");
        }
        binding.btnInvoicePeriod.setOnClickListener(v->showInvoiceMonthPicker());
        binding.btnClearInvoicePeriod.setOnClickListener(v->{selectedMonth=null;selectedYear=null;applyInvoiceFilters();});
        updatePeriodFilterLabel();
    }

    private void updatePeriodFilterLabel(){
        binding.btnInvoicePeriod.setText(selectedMonth==null?"Tất cả các tháng":String.format(java.util.Locale.getDefault(),"Tháng %02d/%04d",selectedMonth,selectedYear));
        binding.btnClearInvoicePeriod.setVisibility(selectedMonth==null?View.GONE:View.VISIBLE);
    }

    private void applyInvoiceFilters(){
        if(binding==null)return;
        updatePeriodFilterLabel();
        filterPrefs.edit().putString(periodPrefKey,selectedMonth==null?"":String.format(java.util.Locale.ROOT,"%04d-%02d",selectedYear,selectedMonth)).apply();
        viewModel.filter(currentStatusFilter,null,selectedMonth,selectedYear);
    }

    private void showInvoiceMonthPicker(){
        java.util.Calendar now=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        android.widget.LinearLayout panel=new android.widget.LinearLayout(requireContext());panel.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        int padding=(int)(20*getResources().getDisplayMetrics().density);panel.setPadding(padding,padding,padding,0);
        android.widget.NumberPicker month=new android.widget.NumberPicker(requireContext());month.setMinValue(1);month.setMaxValue(12);month.setValue(selectedMonth==null?now.get(java.util.Calendar.MONTH)+1:selectedMonth);month.setWrapSelectorWheel(false);
        month.setDisplayedValues(new String[]{"01","02","03","04","05","06","07","08","09","10","11","12"});
        android.widget.NumberPicker year=new android.widget.NumberPicker(requireContext());year.setMinValue(1);year.setMaxValue(9999);year.setValue(selectedYear==null?now.get(java.util.Calendar.YEAR):selectedYear);year.setWrapSelectorWheel(false);
        android.widget.NumberPicker[] pickers={month,year};String[] labels={"Tháng","Năm"};
        for(int i=0;i<2;i++){
            android.widget.LinearLayout column=new android.widget.LinearLayout(requireContext());column.setOrientation(android.widget.LinearLayout.VERTICAL);column.setGravity(android.view.Gravity.CENTER);
            android.widget.TextView label=new android.widget.TextView(requireContext());label.setText(labels[i]);label.setTextSize(14);label.setGravity(android.view.Gravity.CENTER);column.addView(label);column.addView(pickers[i]);
            panel.addView(column,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Lọc hóa đơn theo tháng / năm").setView(panel)
                .setPositiveButton("Áp dụng",(d,w)->{panel.clearFocus();selectedMonth=month.getValue();selectedYear=year.getValue();applyInvoiceFilters();})
                .setNeutralButton("Tất cả tháng",(d,w)->{selectedMonth=null;selectedYear=null;applyInvoiceFilters();})
                .setNegativeButton("Hủy",null).show();
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state){
        super.onSaveInstanceState(state);state.putString("invoice_status",currentStatusFilter);
        if(selectedMonth!=null){state.putInt("invoice_month",selectedMonth);state.putInt("invoice_year",selectedYear);}
    }

    private void observeInvoices() {
        viewModel.getInvoices().observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;

            binding.swipeRefresh.setRefreshing(resource.isLoading());
            if(resource.isLoading()){adapter.setInvoices(null);binding.tvEmpty.setVisibility(View.GONE);}

            if (resource.isSuccess()) {
                if (resource.getData() != null && !resource.getData().isEmpty()) {
                    adapter.setInvoices(resource.getData());
                    binding.tvEmpty.setVisibility(View.GONE);
                } else {
                    adapter.setInvoices(null);
                    binding.tvEmpty.setText(selectedMonth==null ? "Không có hóa đơn phù hợp với bộ lọc." : String.format(java.util.Locale.getDefault(),"Không có hóa đơn tháng %02d/%04d phù hợp với trạng thái đã chọn.",selectedMonth,selectedYear));
                    binding.tvEmpty.setVisibility(View.VISIBLE);
                }
            } else if (resource.isError()) {
                adapter.setInvoices(null);binding.tvEmpty.setText("Không tải được hóa đơn. Vuốt xuống để thử lại.");binding.tvEmpty.setVisibility(View.VISIBLE);
                Toast.makeText(requireContext(), resource.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        viewModel.refresh();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

