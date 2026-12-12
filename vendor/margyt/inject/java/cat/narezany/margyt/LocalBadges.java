package cat.narezany.margyt;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
public final class LocalBadges {
 private static final String PREFS="prosto_local_badges";
 private static final char FIRST='\uF8FD';
 private LocalBadges() {}
 public static boolean selected(int type) {
  try { Context c=Margy.context(); return c!=null && c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean("selected_"+type,false); } catch(Throwable e){return false;}
 }
 public static void setSelected(int type,boolean on) {
  if(type<0||type>2)return;
  try { Context c=Margy.context(); if(c!=null)c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putBoolean("selected_"+type,on).apply(); } catch(Throwable ignored){}
 }
 public static String marksFor(String uid) {
  try { String own=Account.id(); if(uid==null||own==null||!uid.equals(own))return ""; StringBuilder b=new StringBuilder(); for(int i=0;i<3;i++)if(selected(i))b.append((char)(FIRST+i)); return b.toString(); } catch(Throwable e){return "";}
 }
 public static boolean isMark(char c){return c>=FIRST&&c<=FIRST+2;}
 public static int typeFor(char c){return isMark(c)?c-FIRST:-1;}
 public static Drawable picture(Context c,int type,int size){
  if(c==null||type<0||type>2)return null; int n=Math.max(1,size); Bitmap bm=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888); Canvas cv=new Canvas(bm); cv.save(); cv.scale(n/100f,n/100f); Paint p=new Paint(3);
  if(type==0){
   p.setColor(0xFF55D4D8); Path a=new Path(); a.moveTo(50,0); a.cubicTo(68,0,79,10,81,24); a.cubicTo(95,26,100,38,100,50); a.cubicTo(100,65,91,77,80,79); a.cubicTo(78,93,66,100,50,100); a.cubicTo(34,100,22,92,20,79); a.cubicTo(7,77,0,65,0,50); a.cubicTo(0,36,8,26,20,24); a.cubicTo(22,10,34,0,50,0); a.close(); cv.drawPath(a,p);
   p.setColor(Color.WHITE); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(9); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); Path t=new Path(); t.moveTo(35,51); t.lineTo(47,64); t.lineTo(68,39); cv.drawPath(t,p);
  } else if(type==1){
   p.setColor(0xFFF20B55); Path a=new Path(); a.moveTo(48,0); a.lineTo(100,50); a.lineTo(50,100); a.lineTo(0,50); a.close(); cv.drawPath(a,p); p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(android.graphics.Typeface.create("sans-serif-black",1)); p.setTextSize(25); cv.drawText("♪",50,58,p); p.setTextSize(10); cv.drawText("YOU",50,76,p);
  } else {
   p.setColor(0xFF94585E); Path a=new Path(); a.moveTo(36,0); a.lineTo(100,0); a.lineTo(100,64); a.lineTo(64,100); a.lineTo(0,36); a.close(); cv.drawPath(a,p); p.setColor(0xFFE97878); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(17); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); Path m=new Path(); m.moveTo(73,22); m.lineTo(73,66); m.quadTo(73,78,59,78); m.moveTo(73,25); m.lineTo(43,33); m.lineTo(43,72); cv.drawPath(m,p); p.setStyle(Paint.Style.FILL); cv.drawOval(new RectF(29,65,49,84),p); cv.drawOval(new RectF(57,61,78,80),p);
  }
  cv.restore(); return new BitmapDrawable(c.getResources(),bm);
 }
}