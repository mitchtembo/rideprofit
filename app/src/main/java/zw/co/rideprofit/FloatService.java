package zw.co.rideprofit;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.IBinder;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.Locale;

public class FloatService extends Service {
    private WindowManager wm; private View root; private WindowManager.LayoutParams params;
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i!=null&&"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("float","RideProfit calculator",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,FloatService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"float").setSmallIcon(R.drawable.ride_icon).setContentTitle("RideProfit floating calculator").setContentText("Use only while safely parked").addAction(new Notification.Action.Builder(null,"Stop",stop).build()).setOngoing(true).build();
        startForeground(51,n);wm=getSystemService(WindowManager.class);if(root==null){try{bubble();}catch(Exception e){stopSelf();}}return START_NOT_STICKY;
    }
    private GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;}
    private Button button(String label){Button b=new Button(this);b.setText(label);b.setTextColor(Color.parseColor("#101e22"));b.setBackground(bg(Color.parseColor("#b7f16c")));b.setAllCaps(false);return b;}
    private void remove(){if(root!=null&&wm!=null){try{wm.removeView(root);}catch(Exception ignored){}root=null;}}
    private void show(View v,boolean focus,int width){int x=params==null?dp(12):params.x,y=params==null?dp(120):params.y;remove();params=new WindowManager.LayoutParams(width,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,focus?WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL:WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);params.gravity=Gravity.TOP|Gravity.START;params.x=x;params.y=focus?Math.min(y,dp(100)):y;params.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;root=v;wm.addView(v,params);}
    private void bubble(){Button b=button("RP");b.setTextSize(17);show(b,false,dp(62));b.setOnClickListener(v->panel());b.setOnTouchListener(new View.OnTouchListener(){float sx,sy;int ox,oy;boolean moved;public boolean onTouch(View v,MotionEvent e){switch(e.getAction()){case MotionEvent.ACTION_DOWN:sx=e.getRawX();sy=e.getRawY();ox=params.x;oy=params.y;moved=false;return true;case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-sx,dy=e.getRawY()-sy;if(Math.abs(dx)+Math.abs(dy)>dp(8))moved=true;if(moved){params.x=Math.max(0,Math.min(getResources().getDisplayMetrics().widthPixels-dp(62),ox+(int)dx));params.y=Math.max(0,Math.min(getResources().getDisplayMetrics().heightPixels-dp(100),oy+(int)dy));wm.updateViewLayout(root,params);}return true;case MotionEvent.ACTION_UP:if(!moved)v.performClick();return true;default:return true;}}});}
    private EditText field(LinearLayout box,String hint){EditText e=new EditText(this);e.setSingleLine();e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);e.setHint(hint);e.setTextSize(15);e.setTextColor(Color.WHITE);e.setHintTextColor(Color.parseColor("#aabfc0"));box.addView(e,new LinearLayout.LayoutParams(-1,dp(46)));return e;}
    private double get(EditText e,boolean optional){String s=e.getText().toString().trim();if(s.isEmpty()&&optional)return 0;double x=Double.parseDouble(s);if(!Double.isFinite(x)||x<0)throw new IllegalArgumentException();return x;}
    private String money(double x){return String.format(Locale.US,"$%.2f",x);}
    private void panel(){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(12),dp(10),dp(12),dp(12));box.setBackground(bg(Color.parseColor("#192b30")));
        TextView title=new TextView(this);title.setText("RideProfit • Parked use only");title.setTextColor(Color.parseColor("#b7f16c"));title.setTextSize(15);box.addView(title);
        EditText fare=field(box,"Fare ($)"),pickup=field(box,"Pickup km"),trip=field(box,"Passenger km"),extra=field(box,"Empty return km (optional)"),minutes=field(box,"Total minutes incl. waiting");
        TextView result=new TextView(this);result.setTextColor(Color.WHITE);result.setTextSize(16);result.setPadding(0,dp(8),0,dp(8));
        Button calculate=button("Check ride");box.addView(calculate);box.addView(result);
        calculate.setOnClickListener(v->{try{double f=get(fare,false),k=get(pickup,false)+get(trip,false)+get(extra,true),m=get(minutes,false);if(k<=0||m<=0)throw new IllegalArgumentException();JSONObject s=new JSONObject(getSharedPreferences("rideprofit",MODE_PRIVATE).getString("rates","{}"));double cost=k*(s.optDouble("petrol",1.98)/s.optDouble("economy",17.3)+s.optDouble("reserve",.068)),pct=s.optDouble("commission",12)/100,h=s.optDouble("hourly",5),rate=s.optDouble("rate",.45);boolean flat="topup".equals(s.optString("feeMode","topup"));double fee=flat?s.optDouble("flatFee",.625):f*pct,p=f-fee-cost,target=Math.max(k*rate,flat?cost+fee+h*m/60:(cost+h*m/60)/(1-pct));String decision=p<=0?"REJECT / COUNTER":f+1e-9>=target?"ACCEPT":"COUNTEROFFER";result.setText(decision+"\nProfit "+money(p)+" · "+money(p*60/m)+"/hr\nSuggested fare "+money(Math.ceil(target*2-1e-9)/2));}catch(Exception ex){result.setText("Enter valid fare, distances and minutes.");}});
        LinearLayout buttons=new LinearLayout(this);Button close=button("Minimise"),stop=button("Stop");buttons.addView(close,new LinearLayout.LayoutParams(0,dp(46),1));buttons.addView(stop,new LinearLayout.LayoutParams(0,dp(46),1));box.addView(buttons);close.setOnClickListener(v->bubble());stop.setOnClickListener(v->stopSelf());
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.addView(box);int width=Math.min(dp(310),getResources().getDisplayMetrics().widthPixels-dp(16));if(params!=null)params.x=dp(8);show(scroll,true,width);
    }
    @Override public void onDestroy(){remove();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
