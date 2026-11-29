package com.nhatro.app.ui.contracts;


import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import com.nhatro.app.R;
import com.nhatro.app.data.model.ContractStatement;
import com.nhatro.app.databinding.ActivityContractStatementBinding;
import com.nhatro.app.ui.base.BaseActivity;
import com.nhatro.app.ui.invoices.InvoiceDetailActivity;
import com.nhatro.app.utils.ContractStatementHtml;
import com.nhatro.app.viewmodel.ContractViewModel;
import java.util.Calendar;
import java.util.Locale;

public class ContractStatementActivity extends BaseActivity {
    private ActivityContractStatementBinding binding;
    private ContractViewModel viewModel;
    private long contractId;
    private String fromMonth, toMonth;
    private int requestVersion;
    private ContractStatement statement;
    private WebView printView;
    private boolean autoPrintConsumed;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding=ActivityContractStatementBinding.inflate(getLayoutInflater());setContentView(binding.getRoot());
        contractId=getIntent().getLongExtra("contract_id",-1);
        if(contractId<=0){finish();return;}
        if(state!=null){fromMonth=state.getString("from_month");toMonth=state.getString("to_month");autoPrintConsumed=state.getBoolean("auto_print_consumed");}
        viewModel=new ViewModelProvider(this).get(ContractViewModel.class);
        binding.toolbar.setNavigationOnClickListener(v->finish());
        binding.btnFromMonth.setOnClickListener(v->chooseMonth(true));binding.btnToMonth.setOnClickListener(v->chooseMonth(false));
        binding.btnRetryStatement.setOnClickListener(v->loadStatement());
        binding.btnPrintStatement.setOnClickListener(v->printStatement());
    }
    @Override protected void onResume(){super.onResume();if(binding!=null&&contractId>0)loadStatement();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("from_month",fromMonth);state.putString("to_month",toMonth);state.putBoolean("auto_print_consumed",autoPrintConsumed);}
    private void loadStatement(){
        int version=++requestVersion;statement=null;
        binding.btnPrintStatement.setEnabled(false);binding.progressStatement.setVisibility(View.VISIBLE);
        binding.tvStatementError.setVisibility(View.GONE);binding.btnRetryStatement.setVisibility(View.GONE);binding.statementContent.setVisibility(View.GONE);
        viewModel.getContractStatement(contractId,fromMonth,toMonth).observe(this,result->{
            if(version!=requestVersion||isFinishing()||result==null||result.isLoading())return;
            binding.progressStatement.setVisibility(View.GONE);
            if(result.isSuccess()&&result.getData()!=null){
                statement=result.getData();fromMonth=statement.from_month;toMonth=statement.to_month;render();
                if(getIntent().getBooleanExtra("print_statement",false)&&!autoPrintConsumed){autoPrintConsumed=true;printStatement();}
            } else {
                binding.tvStatementError.setText(result.getMessage()==null?"Không tải được dữ liệu thanh toán":result.getMessage());
                binding.tvStatementError.setVisibility(View.VISIBLE);binding.btnRetryStatement.setVisibility(View.VISIBLE);
            }
        });
    }
    private void chooseMonth(boolean from){
        Calendar now=Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        String value=from?fromMonth:toMonth;
        int year=value==null?now.get(Calendar.YEAR):Integer.parseInt(value.substring(0,4));
        int month=value==null?now.get(Calendar.MONTH)+1:Integer.parseInt(value.substring(5));
        android.widget.LinearLayout panel=new android.widget.LinearLayout(this);
        panel.setOrientation(android.widget.LinearLayout.HORIZONTAL);panel.setPadding(dp(20),dp(12),dp(20),0);
        android.widget.NumberPicker months=new android.widget.NumberPicker(this);months.setMinValue(1);months.setMaxValue(12);months.setValue(month);months.setWrapSelectorWheel(false);
        months.setDisplayedValues(new String[]{"01","02","03","04","05","06","07","08","09","10","11","12"});
        android.widget.NumberPicker years=new android.widget.NumberPicker(this);years.setMinValue(1);years.setMaxValue(9999);years.setValue(year);years.setWrapSelectorWheel(false);
        android.widget.NumberPicker[] pickers={months,years};String[] labels={"Tháng","Năm"};
        for(int i=0;i<2;i++){
            android.widget.LinearLayout column=new android.widget.LinearLayout(this);column.setOrientation(android.widget.LinearLayout.VERTICAL);column.setGravity(Gravity.CENTER);
            TextView title=new TextView(this);title.setText(labels[i]);title.setGravity(Gravity.CENTER);title.setTextSize(14);column.addView(title);column.addView(pickers[i]);
            panel.addView(column,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        }
        new AlertDialog.Builder(this).setTitle(from?"Chọn từ tháng / năm":"Chọn đến tháng / năm").setView(panel)
                .setPositiveButton("Áp dụng",(dialog,which)->{
                    panel.clearFocus();String selected=String.format(Locale.ROOT,"%04d-%02d",years.getValue(),months.getValue());
                    if((from&&toMonth!=null&&selected.compareTo(toMonth)>0)||(!from&&fromMonth!=null&&selected.compareTo(fromMonth)<0)){
                        Toast.makeText(this,"Từ tháng phải trước hoặc bằng đến tháng",Toast.LENGTH_LONG).show();return;
                    }
                    if(from)fromMonth=selected;else toMonth=selected;loadStatement();
                }).setNegativeButton("Hủy",null).show();
    }

    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private void render(){
        binding.toolbar.setTitle("Thanh toán · "+statement.contract.getRoomCode());
        binding.tvStatementContract.setText("Hợp đồng #"+contractId+" · Phòng "+statement.contract.getRoomCode()+"\n"+statement.contract.getTenantName());
        binding.btnFromMonth.setText("Từ "+ContractStatement.monthLabel(fromMonth));binding.btnToMonth.setText("Đến "+ContractStatement.monthLabel(toMonth));
        binding.tvStatementInvoiced.setText("Phải trả: "+ContractStatementHtml.money(statement.totals.invoiced));
        binding.tvStatementPaid.setText("Đã thu: "+ContractStatementHtml.money(statement.totals.paid));
        binding.tvStatementDebt.setTextColor(ContextCompat.getColor(this,statement.totals.remaining>0?R.color.status_unpaid_text:R.color.status_available_text));
        binding.tvStatementDebt.setText("Còn thiếu: "+ContractStatementHtml.money(statement.totals.remaining));
        binding.tvStatementCredit.setVisibility(statement.totals.credit>0?View.VISIBLE:View.GONE);
        binding.tvStatementCredit.setText("Dư thanh toán: "+ContractStatementHtml.money(statement.totals.credit)+" · chưa tự bù trừ sang hóa đơn khác");
        binding.tvStatementEmpty.setVisibility(statement.totals.invoice_count==0?View.VISIBLE:View.GONE);
        binding.tableStatement.removeAllViews();
        TableRow header=new TableRow(this);
        addCell(header,"Kỳ / Trạng thái",124,true,R.color.text_primary);addCell(header,"Phải trả",128,true,R.color.text_primary);addCell(header,"Đã thu",128,true,R.color.text_primary);addCell(header,"Còn thiếu",128,true,R.color.text_primary);
        header.setBackgroundColor(ContextCompat.getColor(this,R.color.primary_container));binding.tableStatement.addView(header);
        if(statement.rows!=null)for(ContractStatement.Row row:statement.rows){
            TableRow line=new TableRow(this);
            int color="PAID".equals(row.status)?R.color.status_available_text:"NOT_INVOICED".equals(row.status)?R.color.text_secondary:R.color.status_unpaid_text;
            addCell(line,ContractStatement.monthLabel(row.period)+"\n"+ContractStatement.statusLabel(row.status),124,false,color);
            addCell(line,ContractStatementHtml.money(row.invoiced),128,false,R.color.text_primary);
            addCell(line,ContractStatementHtml.money(row.paid),128,false,R.color.status_available_text);
            addCell(line,ContractStatementHtml.money(row.remaining),128,false,color);
            line.setOnClickListener(v->showMonthDetails(row));line.setContentDescription("Xem thanh toán tháng "+ContractStatement.monthLabel(row.period));
            binding.tableStatement.addView(line);
            View divider=new View(this);divider.setBackgroundColor(ContextCompat.getColor(this,R.color.divider));binding.tableStatement.addView(divider,new android.widget.TableLayout.LayoutParams(-1,dp(1)));
        }
        binding.statementContent.setVisibility(View.VISIBLE);binding.btnPrintStatement.setEnabled(true);
    }
    private void addCell(TableRow row,String value,int width,boolean header,int color){
        TextView text=new TextView(this);text.setText(value);text.setTextSize(header?13:12);text.setTextColor(ContextCompat.getColor(this,color));
        text.setGravity(Gravity.CENTER_VERTICAL);text.setPadding(dp(10),dp(14),dp(10),dp(14));if(header)text.setTypeface(null,Typeface.BOLD);
        row.addView(text,new TableRow.LayoutParams(dp(width),-2));
    }
    private void showMonthDetails(ContractStatement.Row row){
        if(row.invoice_id==null){new AlertDialog.Builder(this).setTitle("Tháng "+ContractStatement.monthLabel(row.period)).setMessage("Chưa lập hóa đơn cho kỳ này. Chưa có số tiền phải thu hoặc thanh toán để đối chiếu.").setPositiveButton("Đóng",null).show();return;}
        StringBuilder text=new StringBuilder("Phải trả: "+ContractStatementHtml.money(row.invoiced)+"\nĐã thu: "+ContractStatementHtml.money(row.paid)+"\nCòn thiếu: "+ContractStatementHtml.money(row.remaining));
        if(row.credit!=null&&row.credit>0)text.append("\nDư thanh toán: ").append(ContractStatementHtml.money(row.credit));
        text.append("\nHạn nộp: ").append(ContractStatementHtml.date(row.due_date)).append("\n\nCác lần nộp tiền:");
        if(row.payments==null||row.payments.isEmpty())text.append("\nChưa ghi nhận thanh toán.");
        else for(ContractStatement.PaymentEntry p:row.payments)text.append("\n\n• ").append(p.paid_date).append("\n").append(ContractStatementHtml.money(p.amount)).append(" · ").append(ContractStatement.paymentMethod(p.method));
        new AlertDialog.Builder(this).setTitle("Tháng "+ContractStatement.monthLabel(row.period)+" · "+ContractStatement.statusLabel(row.status)).setMessage(text.toString())
                .setPositiveButton("Xem hóa đơn",(d,w)->{Intent intent=new Intent(this,InvoiceDetailActivity.class);intent.putExtra("invoice_id",row.invoice_id.longValue());startActivity(intent);}).setNegativeButton("Đóng",null).show();
    }
    private void printStatement(){
        if(statement==null){Toast.makeText(this,"Vui lòng chờ tải dữ liệu thanh toán",Toast.LENGTH_SHORT).show();return;}
        if(printView!=null){printView.destroy();printView=null;}
        printView=new WebView(this);printView.getSettings().setJavaScriptEnabled(false);printView.getSettings().setAllowFileAccess(false);printView.getSettings().setAllowContentAccess(false);
        final String job="DoiChieu_"+statement.contract.getRoomCode()+"_HD"+contractId+"_"+fromMonth+"_"+toMonth;
        printView.setWebViewClient(new WebViewClient(){private boolean started;
            @Override public void onPageFinished(WebView view,String url){
                if(started||isFinishing())return;started=true;
                PrintManager manager=(PrintManager)getSystemService(Context.PRINT_SERVICE);
                if(manager==null){Toast.makeText(ContractStatementActivity.this,"Thiết bị không hỗ trợ in",Toast.LENGTH_LONG).show();return;}
                manager.print(job,view.createPrintDocumentAdapter(job),new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build());
            }
        });
        printView.loadDataWithBaseURL(null,ContractStatementHtml.build(statement),"text/html","UTF-8",null);
    }
    @Override protected void onDestroy(){if(printView!=null){printView.destroy();printView=null;}binding=null;super.onDestroy();}
}
