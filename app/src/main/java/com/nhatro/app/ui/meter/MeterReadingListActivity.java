package com.nhatro.app.ui.meter;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.nhatro.app.data.model.Invoice;
import com.nhatro.app.data.model.Contract;
import com.nhatro.app.data.model.MeterReading;
import com.nhatro.app.data.model.MonthlyMeterRoom;
import com.nhatro.app.data.model.Room;
import com.nhatro.app.data.model.ServiceItem;
import com.nhatro.app.data.repository.Resource;
import com.nhatro.app.databinding.ActivityMeterReadingListBinding;
import com.nhatro.app.ui.adapters.MonthlyMeterAdapter;
import com.nhatro.app.ui.base.BaseActivity;
import com.nhatro.app.utils.CurrencyUtils;
import com.nhatro.app.viewmodel.InvoiceViewModel;
import com.nhatro.app.viewmodel.ContractViewModel;
import com.nhatro.app.viewmodel.MeterReadingViewModel;
import com.nhatro.app.viewmodel.RoomViewModel;
import com.nhatro.app.viewmodel.ServiceViewModel;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;

public class MeterReadingListActivity extends BaseActivity {
    private ActivityMeterReadingListBinding binding;
    private MeterReadingViewModel meterViewModel;
    private RoomViewModel roomViewModel;
    private ServiceViewModel serviceViewModel;
    private InvoiceViewModel invoiceViewModel;
    private ContractViewModel contractViewModel;
    private MonthlyMeterAdapter adapter;

    private final Calendar selectedMonth = Calendar.getInstance();
    private final List<Room> rooms = new ArrayList<>();
    private final List<ServiceItem> services = new ArrayList<>();
    private final List<MeterReading> readings = new ArrayList<>();
    private final List<Invoice> invoices = new ArrayList<>();
    private final List<Contract> contracts = new ArrayList<>();
    private List<MonthlyMeterRoom> monthlyRooms = new ArrayList<>();

    private boolean roomsReady;
    private boolean servicesReady;
    private boolean readingsReady;
    private boolean invoicesReady;
    private boolean contractsReady;
    private int activeFilter = 0; // 0 all, 1 needs input, 2 saved, 3 invoiced

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMeterReadingListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        meterViewModel = new ViewModelProvider(this).get(MeterReadingViewModel.class);
        roomViewModel = new ViewModelProvider(this).get(RoomViewModel.class);
        serviceViewModel = new ViewModelProvider(this).get(ServiceViewModel.class);
        invoiceViewModel = new ViewModelProvider(this).get(InvoiceViewModel.class);
        contractViewModel = new ViewModelProvider(this).get(ContractViewModel.class);
        contractViewModel.filterByStatus(null); // Past months must include ended contracts too.

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        adapter = new MonthlyMeterAdapter();
        adapter.setOnSaveRoomListener(this::saveRoomReadings);
        binding.rvMeterReadings.setLayoutManager(new LinearLayoutManager(this));
        binding.rvMeterReadings.setAdapter(adapter);

        updateMonthLabel();
        if (getIntent().getBooleanExtra("extra_filter_pending", false)) activeFilter = 1;
        setupControls();
        observeData();
    }

    private void setupControls() {
        binding.btnPrevMonth.setOnClickListener(v -> moveMonth(-1));
        binding.btnNextMonth.setOnClickListener(v -> moveMonth(1));
        binding.swipeRefresh.setOnRefreshListener(this::loadAllData);

        binding.etSearchRoom.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderFilteredRooms(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.chipAll.setOnClickListener(v -> chooseFilter(0));
        binding.chipIncomplete.setOnClickListener(v -> chooseFilter(1));
        binding.chipSaved.setOnClickListener(v -> chooseFilter(2));
        binding.chipInvoiced.setOnClickListener(v -> chooseFilter(3));
        if (activeFilter == 1) binding.chipIncomplete.setChecked(true);
    }

    private void observeData() {
        roomViewModel.getRooms().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                rooms.clear();
                if (resource.getData() != null) rooms.addAll(resource.getData());
                roomsReady = true;
                renderWhenReady();
            } else if (resource.isError()) {
                showLoadError(resource.getMessage());
            }
        });

        serviceViewModel.getServices().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                services.clear();
                if (resource.getData() != null) services.addAll(resource.getData());
                servicesReady = true;
                renderWhenReady();
            } else if (resource.isError()) {
                showLoadError(resource.getMessage());
            }
        });

        meterViewModel.getMeterReadings().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                readings.clear();
                if (resource.getData() != null) readings.addAll(resource.getData());
                readingsReady = true;
                renderWhenReady();
            } else if (resource.isError()) {
                showLoadError(resource.getMessage());
            }
        });

        invoiceViewModel.getInvoices().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                invoices.clear();
                if (resource.getData() != null) invoices.addAll(resource.getData());
                invoicesReady = true;
                renderWhenReady();
            } else if (resource.isError()) {
                showLoadError(resource.getMessage());
            }
        });

        contractViewModel.getContracts().observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                contracts.clear();
                if (resource.getData() != null) contracts.addAll(resource.getData());
                contractsReady = true;
                renderWhenReady();
            } else if (resource.isError()) {
                showLoadError(resource.getMessage());
            }
        });
    }

    private void loadAllData() {
        roomsReady = false;
        servicesReady = false;
        readingsReady = false;
        invoicesReady = false;
        contractsReady = false;
        binding.swipeRefresh.setRefreshing(true);
        roomViewModel.refresh();
        serviceViewModel.refresh();
        meterViewModel.filter(null, null, null, null); // all periods are needed to auto-fill prior readings
        loadInvoicesForSelectedMonth();
    }

    private void loadInvoicesForSelectedMonth() {
        invoicesReady = false;
        invoiceViewModel.filter(null, null,
                selectedMonth.get(Calendar.MONTH) + 1,
                selectedMonth.get(Calendar.YEAR));
        contractViewModel.refresh();
    }

    private void moveMonth(int amount) {
        selectedMonth.add(Calendar.MONTH, amount);
        updateMonthLabel();
        binding.swipeRefresh.setRefreshing(true);
        loadInvoicesForSelectedMonth();
        // Readings include previous periods, so no extra request is needed here.
        if (roomsReady && servicesReady && readingsReady) renderWhenReady();
    }

    private void updateMonthLabel() {
        binding.tvSelectedMonth.setText(String.format(Locale.getDefault(), "Tháng %d/%d",
                selectedMonth.get(Calendar.MONTH) + 1, selectedMonth.get(Calendar.YEAR)));
    }

    private void renderWhenReady() {
        if (!roomsReady || !servicesReady || !readingsReady || !invoicesReady || !contractsReady) return;
        monthlyRooms = buildMonthlyRooms();
        updateProgressAndFilters();
        renderFilteredRooms();
        binding.swipeRefresh.setRefreshing(false);
    }

    private List<MonthlyMeterRoom> buildMonthlyRooms() {
        List<MonthlyMeterRoom> result = new ArrayList<>();
        ServiceItem electricService = findService(true);
        ServiceItem waterService = findService(false);
        int month = selectedMonth.get(Calendar.MONTH) + 1;
        int year = selectedMonth.get(Calendar.YEAR);
        Set<Long> rentedRoomIds = new HashSet<>();
        for (Contract contract : contracts) {
            if (contract.getRoomId() != null && contractOverlapsMonth(contract, month, year)) {
                rentedRoomIds.add(contract.getRoomId());
            }
        }

        for (Room room : rooms) {
            if (room.getId() == null || !rentedRoomIds.contains(room.getId())) continue;
            MonthlyMeterRoom summary = new MonthlyMeterRoom();
            summary.setRoomId(room.getId());
            summary.setRoomCode(room.getRoomCode());
            summary.setMonth(month);
            summary.setYear(year);
            summary.setElectric(buildMeterValue(room.getId(), electricService, month, year));
            summary.setWater(buildMeterValue(room.getId(), waterService, month, year));
            boolean complete = summary.getElectric() != null && summary.getElectric().isSaved()
                    && summary.getWater() != null && summary.getWater().isSaved();
            summary.setComplete(complete);

            for (Invoice invoice : invoices) {
                if (room.getId().equals(invoice.getRoomId())) {
                    summary.setHasInvoice(true);
                    summary.setInvoiceId(invoice.getId());
                    break;
                }
            }
            result.add(summary);
        }
        result.sort(Comparator.comparing(MonthlyMeterRoom::getRoomCode, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private boolean contractOverlapsMonth(Contract contract, int month, int year) {
        String status = contract.getStatus();
        if ("CANCELLED".equalsIgnoreCase(status)) return false;

        String contractStart = dateOnly(contract.getStartDate());
        if (contractStart == null) return false;
        String contractEnd = dateOnly(contract.getEndDate());
        // An ACTIVE contract with no end date is ongoing. An ENDED contract without
        // an end date has no reliable occupancy range, so it is not counted.
        if (contractEnd == null && !"ACTIVE".equalsIgnoreCase(status)) return false;

        Calendar monthCalendar = Calendar.getInstance();
        monthCalendar.clear();
        monthCalendar.set(year, month - 1, 1);
        String monthStart = String.format(Locale.US, "%04d-%02d-01", year, month);
        String monthEnd = String.format(Locale.US, "%04d-%02d-%02d", year, month,
                monthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH));

        return contractStart.compareTo(monthEnd) <= 0
                && (contractEnd == null || contractEnd.compareTo(monthStart) >= 0);
    }

    private boolean hasContractForRoomInMonth(Long roomId, int month, int year) {
        for (Contract contract : contracts) {
            if (roomId.equals(contract.getRoomId()) && contractOverlapsMonth(contract, month, year)) return true;
        }
        return false;
    }

    private String dateOnly(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        String date = value.trim();
        return date.length() >= 10 ? date.substring(0, 10) : date;
    }

    private ServiceItem findService(boolean electric) {
        List<ServiceItem> metered = new ArrayList<>();
        for (ServiceItem service : services) {
            if (!Boolean.TRUE.equals(service.getIsMetered())) continue;
            metered.add(service);
            String name = service.getName() != null ? service.getName().toLowerCase(Locale.ROOT) : "";
            String unit = service.getUnit() != null ? service.getUnit().toLowerCase(Locale.ROOT) : "";
            if (electric && (name.contains("điện") || name.contains("dien") || unit.contains("kwh"))) return service;
            if (!electric && (name.contains("nước") || name.contains("nuoc") || unit.contains("m3") || unit.contains("m³"))) return service;
        }
        if (electric && !metered.isEmpty()) return metered.get(0);
        if (!electric && metered.size() > 1) return metered.get(1);
        return null;
    }

    private MonthlyMeterRoom.MeterValue buildMeterValue(Long roomId, ServiceItem service, int month, int year) {
        if (service == null || service.getId() == null) return null;
        MeterReading current = null;
        MeterReading previous = null;
        for (MeterReading reading : readings) {
            if (reading.getRoomId() == null || reading.getServiceId() == null
                    || !roomId.equals(reading.getRoomId()) || !service.getId().equals(reading.getServiceId())) continue;
            if (reading.getYear() == year && reading.getMonth() == month) {
                current = reading;
            } else if ((reading.getYear() < year || (reading.getYear() == year && reading.getMonth() < month))
                    && hasContractForRoomInMonth(roomId, reading.getMonth(), reading.getYear())) {
                if (previous == null || reading.getYear() > previous.getYear()
                        || (reading.getYear() == previous.getYear() && reading.getMonth() > previous.getMonth())) {
                    previous = reading;
                }
            }
        }

        MonthlyMeterRoom.MeterValue value = new MonthlyMeterRoom.MeterValue();
        value.setServiceId(service.getId());
        value.setServiceName(service.getName());
        value.setUnit(service.getUnit());
        value.setUnitPrice(service.getUnitPrice());
        if (current != null) {
            value.setReadingId(current.getId());
            value.setOldValue(current.getOldValue());
            value.setNewValue(current.getNewValue());
            value.setSaved(true);
        } else {
            value.setOldValue(previous != null ? previous.getNewValue() : 0.0);
            value.setSaved(false);
        }
        return value;
    }

    private void updateProgressAndFilters() {
        int total = monthlyRooms.size();
        int complete = 0;
        int pending = 0;
        int invoiced = 0;
        int savedOpen = 0;
        for (MonthlyMeterRoom room : monthlyRooms) {
            if (room.isComplete()) complete++;
            if (room.hasInvoice()) invoiced++;
            else if (room.isComplete()) savedOpen++;
            else pending++;
        }
        if (invoiced > 0) {
            binding.tvProgressPercent.setVisibility(View.GONE);
            binding.progressMonthly.setVisibility(View.GONE);
            if (invoiced == total) {
                binding.tvProgressTitle.setText("Kỳ này đã khóa");
                binding.tvProgressSubtitle.setText(String.format(Locale.getDefault(),
                        "%d/%d phòng đã xuất hóa đơn. Không thể thêm hoặc sửa chỉ số.", invoiced, total));
            } else {
                binding.tvProgressTitle.setText(String.format(Locale.getDefault(),
                        "%d phòng đã khóa do xuất hóa đơn", invoiced));
                binding.tvProgressSubtitle.setText(String.format(Locale.getDefault(),
                        "Còn %d phòng có thể ghi hoặc sửa chỉ số.", Math.max(0, total - invoiced)));
            }
        } else {
            int percent = total == 0 ? 0 : Math.round(complete * 100f / total);
            binding.tvProgressPercent.setVisibility(View.VISIBLE);
            binding.progressMonthly.setVisibility(View.VISIBLE);
            binding.tvProgressTitle.setText(String.format(Locale.getDefault(), "Đã ghi chỉ số: %d/%d phòng", complete, total));
            binding.tvProgressPercent.setText(percent + "%");
            binding.progressMonthly.setProgress(percent);
            binding.tvProgressSubtitle.setText(String.format(Locale.getDefault(), "Còn %d phòng chưa ghi chỉ số.", pending));
        }
        binding.chipAll.setText("Tất cả " + total);
        binding.chipIncomplete.setText("Chưa ghi " + pending);
        binding.chipSaved.setText("Đã ghi, chưa xuất HĐ " + savedOpen);
        binding.chipInvoiced.setText("Đã xuất HĐ " + invoiced);
    }

    private void chooseFilter(int filter) {
        activeFilter = filter;
        if (filter == 0) binding.chipAll.setChecked(true);
        else if (filter == 1) binding.chipIncomplete.setChecked(true);
        else if (filter == 2) binding.chipSaved.setChecked(true);
        else binding.chipInvoiced.setChecked(true);
        renderFilteredRooms();
    }

    private void renderFilteredRooms() {
        if (binding == null || monthlyRooms == null) return;
        String query = binding.etSearchRoom.getText() != null
                ? binding.etSearchRoom.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        List<MonthlyMeterRoom> filtered = new ArrayList<>();
        for (MonthlyMeterRoom room : monthlyRooms) {
            boolean matchesFilter;
            if (activeFilter == 1) matchesFilter = !room.hasInvoice() && !room.isComplete();
            else if (activeFilter == 2) matchesFilter = !room.hasInvoice() && room.isComplete();
            else if (activeFilter == 3) matchesFilter = room.hasInvoice();
            else matchesFilter = true;
            boolean matchesSearch = query.isEmpty() || room.getRoomCode().toLowerCase(Locale.ROOT).contains(query);
            if (matchesFilter && matchesSearch) filtered.add(room);
        }
        adapter.setRooms(filtered);
        binding.tvEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void saveRoomReadings(MonthlyMeterRoom room, String electricNew, String waterNew) {
        if (room.hasInvoice()) {
            Toast.makeText(this, "Kỳ này đã có hóa đơn, không thể sửa chỉ số", Toast.LENGTH_LONG).show();
            return;
        }
        if (room.getElectric() == null || room.getWater() == null) {
            Toast.makeText(this, "Cần cấu hình dịch vụ Điện và Nước tính theo công tơ", Toast.LENGTH_LONG).show();
            return;
        }
        if (electricNew.isEmpty() || waterNew.isEmpty()) {
            Toast.makeText(this, "Nhập đủ số mới của Điện và Nước để lưu phòng", Toast.LENGTH_SHORT).show();
            return;
        }

        List<ReadingSaveOperation> operations = new ArrayList<>();
        try {
            operations.add(buildSaveOperation(room, room.getElectric(), electricNew));
            operations.add(buildSaveOperation(room, room.getWater(), waterNew));
        } catch (IllegalArgumentException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        saveNextOperation(room.getRoomCode(), operations, 0);
    }

    private ReadingSaveOperation buildSaveOperation(MonthlyMeterRoom room, MonthlyMeterRoom.MeterValue meter, String input) {
        if (meter.getServiceId() == null) throw new IllegalArgumentException("Không tìm thấy dịch vụ " + meter.getServiceName());
        double next;
        try {
            next = Double.parseDouble(input.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Vui lòng nhập chỉ số hợp lệ");
        }
        if (next < meter.getOldValue()) {
            throw new IllegalArgumentException("Số mới không được nhỏ hơn số cũ ở " + meter.getServiceName());
        }
        MeterReading reading = new MeterReading();
        reading.setRoomId(room.getRoomId());
        reading.setServiceId(meter.getServiceId());
        reading.setMonth(selectedMonth.get(Calendar.MONTH) + 1);
        reading.setYear(selectedMonth.get(Calendar.YEAR));
        reading.setOldValue(meter.getOldValue());
        reading.setNewValue(next);
        return new ReadingSaveOperation(meter.getReadingId(), reading);
    }

    private void saveNextOperation(String roomCode, List<ReadingSaveOperation> operations, int index) {
        if (index >= operations.size()) {
            Toast.makeText(this, "Đã lưu chỉ số phòng " + roomCode, Toast.LENGTH_SHORT).show();
            refreshPeriodData();
            return;
        }
        ReadingSaveOperation operation = operations.get(index);
        Resource<?> ignored = null;
        if (operation.id == null) {
            meterViewModel.createMeterReading(operation.reading).observe(this, result -> {
                if (result == null || result.isLoading()) return;
                if (result.isSuccess()) saveNextOperation(roomCode, operations, index + 1);
                else handleSaveError(result.getMessage());
            });
        } else {
            meterViewModel.updateMeterReading(operation.id, operation.reading).observe(this, result -> {
                if (result == null || result.isLoading()) return;
                if (result.isSuccess()) saveNextOperation(roomCode, operations, index + 1);
                else handleSaveError(result.getMessage());
            });
        }
    }

    private void handleSaveError(String message) {
        Toast.makeText(this, message != null ? message : "Không lưu được chỉ số", Toast.LENGTH_LONG).show();
        refreshPeriodData();
    }

    private void refreshPeriodData() {
        readingsReady = false;
        invoicesReady = false;
        binding.swipeRefresh.setRefreshing(true);
        meterViewModel.refresh();
        loadInvoicesForSelectedMonth();
    }

    private void showLoadError(String message) {
        binding.swipeRefresh.setRefreshing(false);
        Toast.makeText(this, message != null ? message : "Lỗi tải dữ liệu", Toast.LENGTH_LONG).show();
    }

    private static class ReadingSaveOperation {
        final Long id;
        final MeterReading reading;
        ReadingSaveOperation(Long id, MeterReading reading) {
            this.id = id;
            this.reading = reading;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null) loadAllData();
    }
}

