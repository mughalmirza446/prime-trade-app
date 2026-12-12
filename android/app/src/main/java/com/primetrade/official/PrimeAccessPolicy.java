package com.primetrade.official;
import java.util.Set;
/** Central fail-closed access rules for native PRIME TRADE navigation. */
public final class PrimeAccessPolicy {
 private PrimeAccessPolicy(){}
 public static boolean isGameOnly(String role){return "game_only".equalsIgnoreCase(role==null?"":role.trim());}
 public static boolean isGameSection(String section){return "game".equals(section)||(section!=null&&section.startsWith("game_"));}
 public static boolean hasModule(String role,boolean confirmed,Set<String> permissions,String module){
  if(module==null||module.trim().isEmpty())return false;
  String r=role==null?"":role.trim().toLowerCase(java.util.Locale.ROOT);
  if("owner".equals(r))return true;
  if(isGameOnly(r))return "game".equals(module);
  if("settings".equals(module)||!confirmed||permissions==null)return false;
  return permissions.contains(module);
 }
 public static boolean canSeeBusinessNotifications(String role,boolean confirmed,Set<String> permissions){
  if("owner".equalsIgnoreCase(role==null?"":role.trim()))return true;
  return hasModule(role,confirmed,permissions,"cash_memos")||hasModule(role,confirmed,permissions,"payments")||hasModule(role,confirmed,permissions,"expenses");
 }
 public static boolean canOpenSection(String role,boolean confirmed,Set<String> permissions,String section){
  if(section==null)return false;
  String r=role==null?"":role.trim().toLowerCase(java.util.Locale.ROOT);
  if("owner".equals(r))return true;
  if(isGameOnly(r))return isGameSection(section);
  if(!confirmed)return false;
  if("profile".equals(section))return true;
  if("notifications".equals(section))return canSeeBusinessNotifications(r,true,permissions);
  if("settings".equals(section)||"game_files".equals(section)||"game_settings".equals(section)||"game_notifications".equals(section))return false;
  String module=moduleForSection(section);
  return module!=null&&hasModule(r,true,permissions,module);
 }
 public static String moduleForSection(String section){
  if(section==null)return null;
  switch(section){
   case "dashboard":return "dashboard";case "customers":return "customers";case "products":return "products";
   case "invoices":return "cash_memos";case "payments":return "payments";case "expenses":return "expenses";
   case "warehouse":case "suppliers":return "warehouse";case "reports":return "reports";
   case "game":case "game_snake":case "game_block":case "game_sort":case "game_word":case "game_chess":return "game";
   default:return null;
  }
 }
}
