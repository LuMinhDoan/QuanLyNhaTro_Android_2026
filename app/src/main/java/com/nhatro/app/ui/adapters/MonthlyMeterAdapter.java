package com.nhatro.app.ui.adapters;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.nhatro.app.R;
import com.nhatro.app.data.model.MonthlyMeterRoom;
import com.nhatro.app.utils.CurrencyUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MonthlyMeterAdapter extends RecyclerView.Adapter<MonthlyMeterAdapter.RoomViewHolder> {
    public interface OnSaveRoomListener {
        void onSave(MonthlyMeterRoom room, String electricNewValue, String waterNewValue);
    }

    private final List<MonthlyMeterRoom> rooms = new ArrayList<>();
    private OnSaveRoomListener saveRoomListener;

    public void setOnSaveRoomListener(OnSaveRoomListener listener) {
        this.saveRoomListener = listener;
    }

    public void setRooms(List<MonthlyMeterRoom> items) {
        rooms.clear();
        if (items != null) rooms.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RoomViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_monthly_meter_room, parent, false);
        return new RoomViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RoomViewHolder holder, int position) {
        holder.bind(rooms.get(position));
    }

    @Override
    public int getItemCount() {
        return rooms.size();
    }

    class RoomViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView card;
        private final TextView roomCode;
        private final TextView status;
        private final TextView lockedNotice;
        private final TextView electricOld;
        private final TextView waterOld;
        private final TextView electricReading;
        private final TextView waterReading;
        private final TextView electricPreview;
        private final TextView waterPreview;
        private final TextView total;
        private final TextInputLayout electricLayout;
        private final TextInputLayout waterLayout;
        private final TextInputEditText electricNew;
        private final TextInputEditText waterNew;
        private final MaterialButton saveButton;
        private TextWatcher electricWatcher;
        private TextWatcher waterWatcher;
        private MonthlyMeterRoom boundRoom;

        RoomViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.cardMeterRoom);
            roomCode = itemView.findViewById(R.id.tvRoomCode);
            status = itemView.findViewById(R.id.tvRoomStatus);
            lockedNotice = itemView.findViewById(R.id.tvLockedNotice);
            electricOld = itemView.findViewById(R.id.tvElectricOld);
            waterOld = itemView.findViewById(R.id.tvWaterOld);
            electricReading = itemView.findViewById(R.id.tvElectricReading);
            waterReading = itemView.findViewById(R.id.tvWaterReading);
            electricPreview = itemView.findViewById(R.id.tvElectricPreview);
            waterPreview = itemView.findViewById(R.id.tvWaterPreview);
            total = itemView.findViewById(R.id.tvRoomTotal);
            electricLayout = itemView.findViewById(R.id.tilElectricNew);
            waterLayout = itemView.findViewById(R.id.tilWaterNew);
            electricNew = itemView.findViewById(R.id.etElectricNew);
            waterNew = itemView.findViewById(R.id.etWaterNew);
            saveButton = itemView.findViewById(R.id.btnSaveRoom);
        }

        void bind(MonthlyMeterRoom room) {
            boundRoom = room;
            if (electricWatcher != null) electricNew.removeTextChangedListener(electricWatcher);
            if (waterWatcher != null) waterNew.removeTextChangedListener(waterWatcher);

            boolean locked = room.hasInvoice();
            boolean complete = room.isComplete();
            roomCode.setText("Phòng " + room.getRoomCode());
            if (locked) {
                status.setText("Đã xuất hóa đơn");
                status.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.primary_dark));
                status.setBackgroundResource(R.drawable.bg_badge_occupied);
            } else if (complete) {
                status.setText("Đã lưu");
                status.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.status_available_text));
                status.setBackgroundResource(R.drawable.bg_badge_available);
            } else {
                status.setText("Cần nhập");
                status.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.status_maintenance_text));
                status.setBackgroundResource(R.drawable.bg_badge_maintenance);
            }

            lockedNotice.setVisibility(locked ? View.VISIBLE : View.GONE);
            saveButton.setVisibility(locked ? View.GONE : View.VISIBLE);
            bindMeter(room.getElectric(), electricOld, electricReading, electricLayout, electricNew, electricPreview, locked);
            bindMeter(room.getWater(), waterOld, waterReading, waterLayout, waterNew, waterPreview, locked);
            updateTotal(room);

            electricWatcher = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updatePreviews(); }
                @Override public void afterTextChanged(Editable s) {}
            };
            waterWatcher = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updatePreviews(); }
                @Override public void afterTextChanged(Editable s) {}
            };
            electricNew.addTextChangedListener(electricWatcher);
            waterNew.addTextChangedListener(waterWatcher);
            saveButton.setOnClickListener(v -> {
                if (saveRoomListener != null && boundRoom != null) {
                    saveRoomListener.onSave(boundRoom, textOf(electricNew), textOf(waterNew));
                }
            });
        }

        private void bindMeter(MonthlyMeterRoom.MeterValue meter, TextView oldView, TextView readingView,
                               TextInputLayout inputLayout, TextInputEditText input, TextView preview, boolean locked) {
            if (meter == null) {
                oldView.setText("Chưa cấu hình dịch vụ");
                readingView.setText("Chưa có dịch vụ tính theo công tơ");
                readingView.setVisibility(View.GONE);
                inputLayout.setVisibility(View.GONE);
                input.setText("");
                input.setEnabled(false);
                inputLayout.setEnabled(false);
                preview.setText("");
                return;
            }

            oldView.setText("Cũ: " + formatValue(meter.getOldValue()) + " " + meter.getUnit());
            if (locked) {
                String value = meter.isSaved()
                        ? "Mới: " + formatValue(valueOrZero(meter.getNewValue())) + " " + meter.getUnit()
                        : "Chưa ghi chỉ số";
                readingView.setText(value);
                readingView.setVisibility(View.VISIBLE);
                input.setText(meter.getNewValue() != null ? formatValue(meter.getNewValue()) : "");
                inputLayout.setVisibility(View.GONE);
            } else {
                readingView.setVisibility(View.GONE);
                inputLayout.setVisibility(View.VISIBLE);
                inputLayout.setEnabled(true);
                input.setEnabled(true);
                input.setText(meter.getNewValue() != null ? formatValue(meter.getNewValue()) : "");
            }
            updateMeterPreview(meter, input, preview);
        }

        private void updatePreviews() {
            if (boundRoom == null) return;
            updateMeterPreview(boundRoom.getElectric(), electricNew, electricPreview);
            updateMeterPreview(boundRoom.getWater(), waterNew, waterPreview);
            updateTotal(boundRoom);
        }

        private void updateMeterPreview(MonthlyMeterRoom.MeterValue meter, TextInputEditText input, TextView preview) {
            if (meter == null) {
                preview.setText("");
                return;
            }
            Double newValue = parseValue(textOf(input));
            if (newValue == null) {
                preview.setText(meter.isSaved() ? CurrencyUtils.formatVND(calculateCost(meter.getOldValue(), meter.getNewValue(), meter.getUnitPrice())) : "Nhập số mới để tính tiền");
                return;
            }
            double usage = Math.max(0, newValue - meter.getOldValue());
            long cost = (long) (usage * meter.getUnitPrice());
            preview.setText("Dùng " + formatValue(usage) + " " + meter.getUnit() + " · " + CurrencyUtils.formatVND(cost));
        }

        private void updateTotal(MonthlyMeterRoom room) {
            long sum = calculateShownCost(room.getElectric(), electricNew) + calculateShownCost(room.getWater(), waterNew);
            total.setText("Tổng: " + CurrencyUtils.formatVND(sum));
        }

        private long calculateShownCost(MonthlyMeterRoom.MeterValue meter, TextInputEditText input) {
            if (meter == null) return 0L;
            Double newValue = parseValue(textOf(input));
            if (newValue == null) newValue = meter.getNewValue();
            return calculateCost(meter.getOldValue(), newValue, meter.getUnitPrice());
        }

        private long calculateCost(double oldValue, Double newValue, long unitPrice) {
            if (newValue == null) return 0L;
            return (long) (Math.max(0, newValue - oldValue) * unitPrice);
        }

        private Double parseValue(String value) {
            try { return value == null || value.trim().isEmpty() ? null : Double.parseDouble(value.trim()); }
            catch (NumberFormatException e) { return null; }
        }

        private double valueOrZero(Double value) { return value != null ? value : 0.0; }

        private String textOf(TextInputEditText input) {
            return input.getText() != null ? input.getText().toString().trim() : "";
        }

        private String formatValue(double value) {
            if (value == Math.floor(value)) return String.valueOf((long) value);
            return String.format(Locale.US, "%.1f", value);
        }
    }
}


