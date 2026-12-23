package com.primetrade.official;

import java.util.Set;

/** Central fail-closed access rules for native PRIME TRADE navigation. */
public final class PrimeAccessPolicy {
 private PrimeAccessPolicy(){}

 private static boolean employeeMessagingRole(String role){
  return setOf("owner","owner_assistant","admin","deputy_admin",
   "senior_operations_executive","department_supervisor","staff","warehouse").contains(normalizedRole(role));
 }
 private static String normalizedRole(String role){
  return role==null?"":role.trim().toLowerCase(java.util.Locale.ROOT);
 }

 public static boolean isGameOnly(String role){
  return "game_only".equals(normalizedRole(role));
 }

 /** The eight Blueprint levels are classifications, never permission grants. */
 public static String rankCodeForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return "LEVEL 0";
   case "owner_assistant":return "LEVEL 1";
   case "admin":return "LEVEL 2";
   case "deputy_admin":return "LEVEL 3";
   case "senior_operations_executive":return "LEVEL 4";
   case "department_supervisor":return "LEVEL 5";
   case "staff":return "LEVEL 6";
   case "warehouse":return "LEVEL 7";
   case "game_only":return "GAME ONLY";
   default:return "PENDING";
  }
 }

 public static String rankLabelForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return "OWNER";
   case "owner_assistant":return "OWNER'S ASSISTANT";
   case "admin":return "MAIN BRANCH ADMIN";
   case "deputy_admin":return "DEPUTY ADMIN";
   case "senior_operations_executive":return "SENIOR OPERATIONS EXECUTIVE";
   case "department_supervisor":return "DEPARTMENT SUPERVISOR";
   case "staff":return "STAFF / EMPLOYEE";
   case "warehouse":return "WAREHOUSE OPERATOR";
   case "game_only":return "GAME ZONE PLAYER";
   default:return "PENDING";
  }
 }

 public static int rankLevelForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return 0;
   case "owner_assistant":return 1;
   case "admin":return 2;
   case "deputy_admin":return 3;
   case "senior_operations_executive":return 4;
   case "department_supervisor":return 5;
   case "staff":return 6;
   case "warehouse":return 7;
   default:return -1;
  }
 }

 public static int rankScoreForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return 100;
   case "owner_assistant":return 90;
   case "admin":return 85;
   case "deputy_admin":return 75;
   case "senior_operations_executive":return 65;
   case "department_supervisor":return 50;
   case "staff":return 30;
   case "warehouse":return 20;
   default:return 0;
  }
 }

 public static int rankTextColorForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return 0xFF866127;
   case "owner_assistant":return 0xFF316B5A;
   case "admin":return 0xFF46627A;
   case "deputy_admin":return 0xFF53638F;
   case "senior_operations_executive":return 0xFF94702F;
   case "department_supervisor":return 0xFF647782;
   case "staff":return 0xFF587569;
   case "warehouse":return 0xFF8B6548;
   case "game_only":return 0xFF73559A;
   default:return 0xFF77858C;
  }
 }

 public static int rankBackgroundForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return 0xFFFFF5DF;
   case "owner_assistant":return 0xFFEFF8F3;
   case "admin":return 0xFFEFF5FA;
   case "deputy_admin":return 0xFFF1F2FC;
   case "senior_operations_executive":return 0xFFFFF9EA;
   case "department_supervisor":return 0xFFF0F4F6;
   case "staff":return 0xFFF0F6F2;
   case "warehouse":return 0xFFFAF2EC;
   case "game_only":return 0xFFF4EFFC;
   default:return 0xFFF3F6F7;
  }
 }

 public static int rankBorderForRole(String role){
  switch(normalizedRole(role)){
   case "owner":return 0xFFE8D3A5;
   case "owner_assistant":return 0xFFBADFD4;
   case "admin":return 0xFFC8D7E4;
   case "deputy_admin":return 0xFFC8D2EF;
   case "senior_operations_executive":return 0xFFE9D2A2;
   case "department_supervisor":return 0xFFD1DBE0;
   case "staff":return 0xFFD9E5DF;
   case "warehouse":return 0xFFDECBBA;
   case "game_only":return 0xFFDBCEF1;
   default:return 0xFFE0E6E8;
  }
 }

 public static boolean isGameSection(String section){
  return "game".equals(section)||(section!=null&&section.startsWith("game_"));
 }

 private static boolean isPlayableGameSection(String section){
  // All playable Game Zone routes share the game_/game namespace. Keeping this
  // single rule prevents new native titles from being hidden by an outdated list.
  // It grants no business modules: customer, finance, inventory and admin routes
  // remain governed by their own independent permissions below.
  return isGameSection(section);
 }

 private static boolean inRoleCeiling(String role,String module,String department){
  if(module==null||module.trim().isEmpty())return false;
  String r=normalizedRole(role);
  if("owner".equals(r))return true;
  if("settings".equals(module))return "admin".equals(r);
  // Game Zone is a default sign-in feature for every employee rank; it does not need Owner approval.
  // Game Zone Player remains the only non-employee profile and receives no business modules.
  if("game".equals(module))return setOf(
    "owner_assistant","admin","deputy_admin","senior_operations_executive",
    "department_supervisor","staff","warehouse","applicant"
  ).contains(r);
  if("owner_assistant".equals(r)){
   return setOf("dashboard","customers","cash_memos","payments","reports").contains(module);
  }
  if("admin".equals(r)||"deputy_admin".equals(r)||"staff".equals(r)){
   return setOf("dashboard","customers","products","warehouse","cash_memos","payments","expenses","reports").contains(module);
  }
  if("senior_operations_executive".equals(r)){
   return setOf("dashboard","cash_memos","payments").contains(module);
  }
  if("warehouse".equals(r))return "products".equals(module)||"warehouse".equals(module);
  if("department_supervisor".equals(r)){
   String d=department==null?"":department.trim().toLowerCase(java.util.Locale.ROOT);
   if("sales".equals(d))return setOf("dashboard","customers","cash_memos","payments","reports").contains(module);
   if("warehouse".equals(d))return "products".equals(module)||"warehouse".equals(module);
   if("finance".equals(d)||"accounts".equals(d))return setOf("payments","expenses","reports").contains(module);
   if("operations".equals(d))return setOf("dashboard","customers","products","warehouse","cash_memos","payments","expenses","reports").contains(module);
   if("purchasing".equals(d))return setOf("products","warehouse","expenses","reports").contains(module);
   if("customer_service".equals(d))return setOf("dashboard","customers","cash_memos","payments").contains(module);
  }
  return false;
 }

 private static Set<String> setOf(String... values){
  return new java.util.HashSet<>(java.util.Arrays.asList(values));
 }

 public static boolean hasModule(String role,boolean confirmed,Set<String> permissions,String module){
  return hasModule(role,confirmed,permissions,module,"");
 }

 public static boolean hasModule(String role,boolean confirmed,Set<String> permissions,String module,String department){
  if(module==null||module.trim().isEmpty())return false;
  String r=normalizedRole(role);
  if("owner".equals(r))return true;
  if("messages".equals(module))return employeeMessagingRole(r);
  if(isGameOnly(r))return "game".equals(module);
  if("game".equals(module))return inRoleCeiling(r,module,department);
  if("settings".equals(module))return "admin".equals(r);
  if(!confirmed||permissions==null||!permissions.contains(module))return false;
  return inRoleCeiling(r,module,department);
 }

 /** Server-mirrored record-history visibility; cached rows must follow the same rule. */
 public static boolean canViewBusinessRecords(String role,boolean confirmed,String recordType){
  String r=normalizedRole(role);
  if("owner".equals(r))return true;
  if(!confirmed)return false;
  if("admin".equals(r)||"deputy_admin".equals(r))return true;
  if("senior_operations_executive".equals(r)){
   return setOf("invoices","payments","cash_memos").contains(
     recordType==null?"":recordType.trim().toLowerCase(java.util.Locale.ROOT));
  }
  return false;
 }

 /** Only the Owner and Owner-confirmed branch administrators may download records. */
 public static boolean canDownloadBusinessRecords(String role,boolean confirmed){
  String r=normalizedRole(role);
  return "owner".equals(r)||(confirmed&&("admin".equals(r)||"deputy_admin".equals(r)));
 }

 /** Admin, Deputy Admin and Senior Operations are read-only business-record roles. */
 public static boolean isBusinessRecordReadOnly(String role,boolean confirmed){
  if("owner".equals(normalizedRole(role))||!confirmed)return false;
  String r=normalizedRole(role);
  return "admin".equals(r)||"deputy_admin".equals(r)||"senior_operations_executive".equals(r);
 }

 /** Non-owner record sharing is deliberately unavailable for the read-only ranks. */
 public static boolean canShareBusinessRecords(String role,boolean confirmed){
  String r=normalizedRole(role);
  return "owner".equals(r);
 }

 public static boolean canSeeBusinessNotifications(String role,boolean confirmed,Set<String> permissions){
  return canSeeBusinessNotifications(role,confirmed,permissions,"");
 }

 public static boolean canSeeBusinessNotifications(String role,boolean confirmed,Set<String> permissions,String department){
  if("owner".equals(normalizedRole(role)))return true;
  return hasModule(role,confirmed,permissions,"cash_memos",department)
    ||hasModule(role,confirmed,permissions,"payments",department)
    ||hasModule(role,confirmed,permissions,"expenses",department);
 }

 public static boolean canOpenSection(String role,boolean confirmed,Set<String> permissions,String section){
  return canOpenSection(role,confirmed,permissions,section,"");
 }

 public static boolean canOpenSection(String role,boolean confirmed,Set<String> permissions,String section,String department){
  if(section==null)return false;
  String r=normalizedRole(role);
  if("owner".equals(r))return true;
  if("chat".equals(section))return employeeMessagingRole(r);
  if(isGameOnly(r))return isGameSection(section);
  if("applicant".equals(r))return isPlayableGameSection(section);
  // Game Zone is available immediately to every employee rank, independent of
  // the separate Owner decision that grants business modules.
  if(isPlayableGameSection(section))return inRoleCeiling(r,"game",department);
  // Main Branch Admin retains the native app Settings/update route. This is not
  // business security administration and never grants Settings API access.
  if("settings".equals(section))return "admin".equals(r);
  if(!confirmed)return false;
  if("profile".equals(section))return true;
  if("rank-requests".equals(section)){
   if("owner".equals(r))return true;
   if("owner_assistant".equals(r)||"admin".equals(r)||"deputy_admin".equals(r))
    return hasModule(r,true,permissions,"reports",department);
   return "senior_operations_executive".equals(r)
      ||"department_supervisor".equals(r)
      ||"staff".equals(r)
      ||"warehouse".equals(r);
  }
  if("notifications".equals(section))return canSeeBusinessNotifications(r,true,permissions,department);
  if("game_files".equals(section)||"game_settings".equals(section)||"game_notifications".equals(section))return false;
  String module=moduleForSection(section);
  return module!=null&&hasModule(r,true,permissions,module,department);
 }

 public static String moduleForSection(String section){
  if(section==null)return null;
  switch(section){
   case "dashboard":return "dashboard";
   case "customers":return "customers";
   case "products":return "products";
   case "smart_inventory":return "products";
   case "invoices":return "cash_memos";
   case "payments":return "payments";
   case "expenses":return "expenses";
   case "warehouse":case "suppliers":return "warehouse";
   case "reports":return "reports";
   case "chat":return "messages";
   case "game":case "game_snake":case "game_block":case "game_sort":case "game_word":case "game_chess":case "game_reflex":return "game";
   default:return null;
  }
 }
}
