package com.apptech.loop;
import java.util.*;
/** 하루 횟수를 다 채운 미션이 그날 다시 울리지 않는지 1분씩 돌려 보는 점검 (휴대폰 없이 PC에서). */
public class LimitCheck {
  static int fail=0;
  static long at(int d,int h,int mi){Calendar c=Calendar.getInstance();c.clear();c.set(2026,11,d,h,mi,0);return c.getTimeInMillis();}
  static void ck(String n,boolean ok){System.out.println((ok?"ok   ":"FAIL ")+n);if(!ok)fail++;}
  static Mission m(int type){Mission m=new Mission();m.id="x";m.pkg="p";m.type=type;m.lastDone=at(22,23,0);return m;}
  /** from~to 를 1분씩 돌며 소리 난 시각들 */
  static List<String> rings(Mission m,long from,long to){Set<String> old=new HashSet<>();List<String> o=new ArrayList<>();
    for(long t=from;t<to;t+=60000){List<Mission> q=new ArrayList<>();if(m.isDue(t))q.add(m);Alerts.Result r=Alerts.decide(q,old,t,false,Alerts.OFF);old=r.record;if(r.sound)o.add(Mission.day(t)%100+"일 "+Mission.hm(Mission.minuteOfDay(t)));}return o;}
  public static void main(String[] a){
    for(int type: new int[]{Mission.EVERY,Mission.TIMES,Mission.AFTER}){
      Mission m=m(type);m.times="08:00,10:00,12:00,14:00,16:00";m.maxPerDay=3;
      for(int i=0;i<3;i++){long t=at(23,8+2*i,5);ck("type"+type+" due "+i,m.isDue(t));m.finishCycle(t);}
      ck("type"+type+" 최대 3번 끝낸 뒤 그날 안 울림 "+rings(m,at(23,12,6),at(24,0,0)),rings(m,at(23,12,6),at(24,0,0)).isEmpty());
      ck("type"+type+" 다음 알림은 내일",Mission.day(m.nextAfter(at(23,12,6)))==20261224);
      ck("type"+type+" 내일 다시 울림",!rings(m,at(24,0,0),at(24,12,0)).isEmpty());
    }
    for(int type: new int[]{Mission.EVERY,Mission.TIMES,Mission.AFTER}) for(int how=0;how<2;how++){
      Mission m=m(type);m.times="08:00,10:00,12:00,14:00";m.steps="광고 ×5 [하루1번]";long t=at(23,10,5);
      if(how==0)m.finishCycle(t);else for(int i=1;i<=5;i++)m.setCount(0,i,t);
      List<String> r=rings(m,t+60000,at(24,0,0));
      ck("type"+type+(how==0?" 다했어요/열면완료":" +1 다섯 번")+" 하루 ×5 뒤 안 울림 "+r,r.isEmpty());
      ck("   다음 알림 표시는 내일",Mission.day(m.nextAfter(t+60000))==20261224);
      ck("   내일 다시 울림",!rings(m,at(24,0,0),at(24,12,0)).isEmpty());
    }
    {Mission m=m(Mission.EVERY);m.start=20*60;m.end=2*60;m.offset=30;m.maxPerDay=2;
      m.finishCycle(at(23,20,31));m.finishCycle(at(23,21,31));
      List<String> r=rings(m,at(23,21,32),at(24,0,30));ck("자정 넘는 활동 시간: 어제 회차가 0시에 안 울림 "+r,r.isEmpty());
      ck("   오늘 첫 회차는 울림",!rings(m,at(24,0,0),at(24,1,0)).isEmpty());}
    for(boolean due:new boolean[]{true,false}){Mission m=m(Mission.EVERY);m.maxPerDay=5;m.finishCycle(at(23,9,1));long t=due?at(23,10,1):at(23,9,30);
      m.finishDay(t);
      ck("오늘 5번 다 했어요 (할 차례 "+due+")",m.doneToday(t)==5&&rings(m,t,at(24,0,0)).isEmpty());ck("   내일 다시 울림",!rings(m,at(24,0,0),at(24,12,0)).isEmpty());}
    System.out.println("실패 "+fail);
    if(fail>0)System.exit(1);
  }}
