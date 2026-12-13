package com.primetrade.official;
import java.util.Set;
/** Central fail-closed access rules for native PRIME TRADE navigation. */
public final class PrimeAccessPolicy {
 private PrimeAccessPolicy(){}
 public static boolean isGameOnly(String role){return "game_only".equalsIgnoreCase(role==null?"":role.trim());}
 private static String normalizedRole(String role){return role==null?"":role.trim().toLowerCase(java.util.Locale.ROOT);}
 /** Rank is a visual classification derived from the trusted role; it never grants access. */
 public static String rankCodeForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return "R5";case "admin":return "R4";case "staff":return "R3";
   case "warehouse":return "R2";case "game_only":return "R1";default:return "--";
  }
 }
 public static String rankLabelForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return "PRIME";case "admin":return "DIAMOND";case "staff":return "GOLD";
   case "warehouse":return "SILVER";case "game_only":return "ARCADE";default:return "PENDING";
  }
 }
 public static int rankLevelForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return 5;case "admin":return 4;case "staff":return 3;
   case "warehouse":return 2;case "game_only":return 1;default:return 0;
  }
 }
 public static int rankTextColorForRole(String role){
  switch(normalizedRole(role)){
   case "owner":case "staff":return 0xFF866127;
   case "admin":return 0xFF456782;
   case "warehouse":return 0xFF647782;
   case "game_only":return 0xFF73559A;
   default:return 0xFF77858C;
  }
 }
 public static int rankBackgroundForRole(String role){
  switch(normalizedRole(role)){
   case "owner":case "staff":return 0xFFFFF5DF;
   case "admin":return 0xFFEFF5FA;
   case "warehouse":return 0xFFF0F4F6;
   case "game_only":return 0xFFF4EFFC;
   default:return 0xFFF3F6F7;
  }
 }
 public static int rankBorderForRole(String role){
  switch(normalizedRole(role)){
   case "owner":case "staff":return 0xFFE8D3A5;
   case "admin":return 0xFFC8D7E4;
   case "warehouse":return 0xFFD5DFE3;
   case "game_only":return 0xFFDBCEF1;
   default:return 0xFFE0E6E8;
  }
 }
 public static boolean isGameSection(String section){return "game".equals(section)||(section!=null&&section.startsWith("game_"));}
 public static boolean hasModule(String role,boolean confirmed,Set<String> permissions,String module){
  if(module==null||module.trim().isEmpty())return false;
  String r=role==null?"":role.trim().toLowerCase(java.util.Locale.ROOT);
  if("owner".equals(r))return true;
  if(isGameOnly(r))return "game".equals(module);
  // The Owner-assigned Admin role always retains device settings and signed app updates.
  // Business permissions remain independently owner-controlled and fail-closed.
  if("settings".equals(module))return "admin".equals(r);
  if(!confirmed||permissions==null)return false;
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
  // Admin must always have a route to Check & Download Update, even before module grants.
  if("settings".equals(section))return "admin".equals(r);
  if(!confirmed)return false;
  if("profile".equals(section))return true;
  if("notifications".equals(section))return canSeeBusinessNotifications(r,true,permissions);
  if("game_files".equals(section)||"game_settings".equals(section)||"game_notifications".equals(section))return false;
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
