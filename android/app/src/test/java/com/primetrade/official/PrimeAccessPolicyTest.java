package com.primetrade.official;
import org.junit.Test;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PrimeAccessPolicyTest {
 private Set<String> set(String... values){return new HashSet<>(Arrays.asList(values));}

 @Test public void allEightBlueprintLevelsHaveExactServerDerivedLabels(){
  assertEquals("LEVEL 0",PrimeAccessPolicy.rankCodeForRole("owner"));
  assertEquals("OWNER",PrimeAccessPolicy.rankLabelForRole("owner"));
  assertEquals(0,PrimeAccessPolicy.rankLevelForRole("owner"));
  assertEquals(100,PrimeAccessPolicy.rankScoreForRole("owner"));

  assertEquals("LEVEL 1",PrimeAccessPolicy.rankCodeForRole("owner_assistant"));
  assertEquals("OWNER'S ASSISTANT",PrimeAccessPolicy.rankLabelForRole("owner_assistant"));
  assertEquals(90,PrimeAccessPolicy.rankScoreForRole("owner_assistant"));

  assertEquals("LEVEL 2",PrimeAccessPolicy.rankCodeForRole("admin"));
  assertEquals("MAIN BRANCH ADMIN",PrimeAccessPolicy.rankLabelForRole("admin"));
  assertEquals(85,PrimeAccessPolicy.rankScoreForRole("admin"));

  assertEquals("LEVEL 3",PrimeAccessPolicy.rankCodeForRole("deputy_admin"));
  assertEquals("DEPUTY ADMIN",PrimeAccessPolicy.rankLabelForRole("deputy_admin"));
  assertEquals(75,PrimeAccessPolicy.rankScoreForRole("deputy_admin"));

  assertEquals("LEVEL 4",PrimeAccessPolicy.rankCodeForRole("senior_operations_executive"));
  assertEquals("SENIOR OPERATIONS EXECUTIVE",PrimeAccessPolicy.rankLabelForRole("senior_operations_executive"));
  assertEquals(65,PrimeAccessPolicy.rankScoreForRole("senior_operations_executive"));

  assertEquals("LEVEL 5",PrimeAccessPolicy.rankCodeForRole("department_supervisor"));
  assertEquals("DEPARTMENT SUPERVISOR",PrimeAccessPolicy.rankLabelForRole("department_supervisor"));
  assertEquals(50,PrimeAccessPolicy.rankScoreForRole("department_supervisor"));

  assertEquals("LEVEL 6",PrimeAccessPolicy.rankCodeForRole("staff"));
  assertEquals("STAFF / EMPLOYEE",PrimeAccessPolicy.rankLabelForRole("staff"));
  assertEquals(30,PrimeAccessPolicy.rankScoreForRole("staff"));

  assertEquals("LEVEL 7",PrimeAccessPolicy.rankCodeForRole("warehouse"));
  assertEquals("WAREHOUSE OPERATOR",PrimeAccessPolicy.rankLabelForRole("warehouse"));
  assertEquals(20,PrimeAccessPolicy.rankScoreForRole("warehouse"));
 }

 @Test public void gameZoneIsSeparateAndNotAnEmployeeRank(){
  assertTrue(PrimeAccessPolicy.isGameOnly("game_only"));
  assertEquals("GAME ONLY",PrimeAccessPolicy.rankCodeForRole("game_only"));
  assertEquals("GAME ZONE PLAYER",PrimeAccessPolicy.rankLabelForRole("game_only"));
  assertEquals(-1,PrimeAccessPolicy.rankLevelForRole("game_only"));
  assertEquals(0,PrimeAccessPolicy.rankScoreForRole("game_only"));
 }

 @Test public void rankLabelsDoNotGrantAnyBusinessPermission(){
  Set<String> none=set();
  for(String role:Arrays.asList("owner_assistant","admin","deputy_admin","senior_operations_executive","department_supervisor","staff","warehouse")){
   assertFalse(role,PrimeAccessPolicy.hasModule(role,false,none,"customers"));
   assertFalse(role,PrimeAccessPolicy.canOpenSection(role,false,none,"customers"));
  }
  assertTrue(PrimeAccessPolicy.hasModule("owner",false,none,"customers"));
 }

 @Test public void ownerAssistantIsReadOnlyOversightAndNotAdmin(){
  Set<String> selected=set("dashboard","customers","cash_memos","payments","reports");
  assertTrue(PrimeAccessPolicy.canOpenSection("owner_assistant",true,selected,"dashboard"));
  assertTrue(PrimeAccessPolicy.canOpenSection("owner_assistant",true,selected,"reports"));
  assertTrue(PrimeAccessPolicy.canSeeBusinessNotifications("owner_assistant",true,selected));
  assertFalse(PrimeAccessPolicy.canOpenSection("owner_assistant",true,selected,"settings"));
  assertFalse(PrimeAccessPolicy.hasModule("owner_assistant",true,selected,"expenses"));
 }

 @Test public void everySignedInEmployeeRankGetsGameZoneWithoutOwnerApproval(){
  for(String role:Arrays.asList("owner_assistant","admin","deputy_admin","senior_operations_executive","department_supervisor","staff","warehouse")){
   assertTrue(role+" gets Game Zone without Owner module approval",PrimeAccessPolicy.hasModule(role,false,set(),"game"));
   assertTrue(role+" can open Game Zone without Owner module approval",PrimeAccessPolicy.canOpenSection(role,false,set(),"game"));
   String[] allGamePages={"game_snake","game_block","game_sort","game_word","game_chess",
    "game_reflex","game_merge","game_memory","game_sudoku","game_tetris","game_connect",
    "game_checkers","game_tictactoe","game_mines","game_lights"};
   for(String gamePage:allGamePages){
    assertTrue(role+" can open "+gamePage+" without Owner business-module approval",
      PrimeAccessPolicy.canOpenSection(role,false,set(),gamePage));
   }
   assertEquals("game",PrimeAccessPolicy.moduleForSection("game_reflex"));
   assertFalse(role+" cannot open customer records before Owner approval",PrimeAccessPolicy.hasModule(role,false,set(),"customers"));
  }
  assertTrue("A newly verified applicant gets only Game Zone",PrimeAccessPolicy.hasModule("applicant",false,set(),"game"));
  assertTrue("A newly verified applicant can open Game Zone",PrimeAccessPolicy.canOpenSection("applicant",false,set("game"),"game"));
  for(String gamePage:Arrays.asList("game_snake","game_block","game_sort","game_word","game_chess",
    "game_reflex","game_merge","game_memory","game_sudoku","game_tetris","game_connect",
    "game_checkers","game_tictactoe","game_mines","game_lights")){
   assertTrue("A newly verified applicant can open "+gamePage,
     PrimeAccessPolicy.canOpenSection("applicant",false,set("game"),gamePage));
  }
  assertFalse("An applicant cannot open the business dashboard",PrimeAccessPolicy.canOpenSection("applicant",false,set("game"),"dashboard"));
  assertFalse("An applicant cannot view invoices",PrimeAccessPolicy.canViewBusinessRecords("applicant",false,"invoices"));
  assertTrue("Owner always has Game Zone",PrimeAccessPolicy.hasModule("owner",false,set(),"game"));
  assertTrue("Game Zone Player has only Game Zone",PrimeAccessPolicy.hasModule("game_only",false,set(),"game"));
  assertTrue("Game Zone Player can open Tap Rush",PrimeAccessPolicy.canOpenSection("game_only",true,set("game"),"game_reflex"));
  assertTrue("Main Branch Admin keeps only the native app/update Settings route",PrimeAccessPolicy.canOpenSection("admin",true,set(),"settings"));
  assertFalse("Deputy Admin cannot open security settings",PrimeAccessPolicy.canOpenSection("deputy_admin",true,set(),"settings"));
 }

 @Test public void seniorOperationsIsLimitedToCashMenuRecordsAndPaymentsReadOnly(){
  Set<String> selected=set("dashboard","cash_memos","payments","game","customers","products","warehouse","reports","expenses");
  assertTrue(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"invoices"));
  assertTrue(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"payments"));
  assertTrue(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"game"));
  assertFalse(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"customers"));
  assertFalse(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"products"));
  assertFalse(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"warehouse"));
  assertFalse(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"expenses"));
  assertFalse(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"reports"));
  assertFalse(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"settings"));
 }

 @Test public void supervisorIsRestrictedToAssignedDepartment(){
  Set<String> selected=set("dashboard","customers","products","warehouse","cash_memos","payments","expenses","reports");
  assertTrue(PrimeAccessPolicy.canOpenSection("department_supervisor",true,selected,"invoices","sales"));
  assertFalse(PrimeAccessPolicy.canOpenSection("department_supervisor",true,selected,"warehouse","sales"));
  assertTrue(PrimeAccessPolicy.canOpenSection("department_supervisor",true,selected,"warehouse","warehouse"));
  assertFalse(PrimeAccessPolicy.canOpenSection("department_supervisor",true,selected,"customers","warehouse"));
  assertTrue(PrimeAccessPolicy.canOpenSection("department_supervisor",true,selected,"expenses","finance"));
 }

 @Test public void warehouseOperatorIsLimitedToStockAndWarehouse(){
  Set<String> selected=set("products","warehouse","customers","cash_memos","payments");
  assertTrue(PrimeAccessPolicy.canOpenSection("warehouse",true,selected,"products"));
  assertTrue(PrimeAccessPolicy.canOpenSection("warehouse",true,selected,"warehouse"));
  assertFalse(PrimeAccessPolicy.canOpenSection("warehouse",true,selected,"customers"));
  assertFalse(PrimeAccessPolicy.canOpenSection("warehouse",true,selected,"invoices"));
 }

 @Test public void staffNeedsOwnerConfirmedExactModules(){
  Set<String> selected=set("dashboard","cash_memos");
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",false,selected,"dashboard"));
  assertTrue(PrimeAccessPolicy.canOpenSection("staff",true,selected,"dashboard"));
  assertTrue(PrimeAccessPolicy.canOpenSection("staff",true,selected,"invoices"));
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",true,selected,"customers"));
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",true,selected,"settings"));
 }

 @Test public void deputyAdminSeesEveryOwnerApprovedBusinessModuleButNotOwnerSettings(){
  Set<String> permissions=set("dashboard","customers","cash_memos","products","warehouse",
    "payments","expenses","reports","game");
  for(String section:Arrays.asList("dashboard","customers","invoices","products","warehouse",
    "payments","expenses","reports","game","game_chess")){
   assertTrue("Deputy Admin can open Owner-approved module "+section,
     PrimeAccessPolicy.canOpenSection("deputy_admin",true,permissions,section));
  }
  assertFalse("Deputy Admin cannot open Main Branch Admin / Owner settings",
    PrimeAccessPolicy.canOpenSection("deputy_admin",true,permissions,"settings"));
  assertFalse("A stale unconfirmed cache must never expose business modules",
    PrimeAccessPolicy.canOpenSection("deputy_admin",false,permissions,"dashboard"));
 }

 @Test public void gameOnlySeesGamePagesAndNotTheEmployeeWorkspace(){
  Set<String> p=set("game");
  for(String section:Arrays.asList("game","game_snake","game_block","game_sort","game_word","game_chess",
    "game_reflex","game_merge","game_memory","game_sudoku","game_tetris","game_connect",
    "game_checkers","game_tictactoe","game_mines","game_lights","game_settings","game_files","game_notifications")){
   assertTrue(section,PrimeAccessPolicy.canOpenSection("game_only",true,p,section));
  }
  for(String section:Arrays.asList("dashboard","customers","products","invoices","payments","expenses","warehouse","suppliers","reports","profile","settings","notifications")){
   assertFalse(section,PrimeAccessPolicy.canOpenSection("game_only",true,p,section));
  }
 }

 @Test public void adminRetainsOnlyNativeUpdateSettingsRoute(){
  Set<String> none=set();
  assertTrue(PrimeAccessPolicy.canOpenSection("admin",false,none,"settings"));
  assertTrue(PrimeAccessPolicy.hasModule("admin",false,none,"settings"));
  assertFalse(PrimeAccessPolicy.canOpenSection("admin",true,none,"customers"));
  assertFalse(PrimeAccessPolicy.hasModule("admin",true,none,"payments"));
 }

 @Test public void ownerRetainsFullWorkspace(){
  Set<String> none=set();
  assertTrue(PrimeAccessPolicy.canOpenSection("owner",true,none,"dashboard"));
  assertTrue(PrimeAccessPolicy.canOpenSection("owner",true,none,"settings"));
  assertTrue(PrimeAccessPolicy.canOpenSection("owner",true,none,"notifications"));
 }


 @Test public void rankRequestsFollowTheBlueprintAndReportsGate(){
  Set<String> reports=set("reports","dashboard","customers","cash_memos","payments");
  Set<String> noReports=set("dashboard","customers");
  assertTrue("Owner may review the full rank queue",PrimeAccessPolicy.canOpenSection("owner",true,set(),"rank-requests"));
  assertTrue("Owner Assistant can review and request appointments with Reports",PrimeAccessPolicy.canOpenSection("owner_assistant",true,reports,"rank-requests"));
  assertFalse("Owner Assistant cannot open the queue without Reports",PrimeAccessPolicy.canOpenSection("owner_assistant",true,noReports,"rank-requests"));
  assertTrue("Main Admin can recommend Deputy/Senior with Reports",PrimeAccessPolicy.canOpenSection("admin",true,reports,"rank-requests"));
  assertFalse("Main Admin cannot open the rank queue without Reports",PrimeAccessPolicy.canOpenSection("admin",true,noReports,"rank-requests"));
  assertTrue("Deputy can submit a limited self-request with Reports",PrimeAccessPolicy.canOpenSection("deputy_admin",true,reports,"rank-requests"));
  assertFalse("Deputy cannot access the queue without Reports",PrimeAccessPolicy.canOpenSection("deputy_admin",true,noReports,"rank-requests"));
  for(String role:Arrays.asList("senior_operations_executive","department_supervisor","staff","warehouse")){
   assertTrue(role+" can request their next promotion after Owner confirmation",PrimeAccessPolicy.canOpenSection(role,true,set(),"rank-requests"));
   assertFalse(role+" cannot use rank requests before Owner confirmation",PrimeAccessPolicy.canOpenSection(role,false,set(),"rank-requests"));
  }
  assertFalse("Game Zone never sees business rank requests",PrimeAccessPolicy.canOpenSection("game_only",true,set("game"),"rank-requests"));
 }

 @Test public void permissionRequestsCannotEscapeExistingRankAndDepartmentCeilings(){
  Set<String> selected=set("dashboard","customers","products","warehouse","cash_memos","payments","expenses","reports","game");
  assertTrue("Main Admin can request a module allowed by their rank",PrimeAccessPolicy.hasModule("admin",true,selected,"reports"));
  assertTrue("Main Admin receives automatic Game Zone after Owner confirmation",PrimeAccessPolicy.hasModule("admin",true,selected,"game"));
  assertTrue("Deputy can request a permitted payment module",PrimeAccessPolicy.hasModule("deputy_admin",true,selected,"payments"));
  assertTrue("Deputy receives automatic Game Zone after Owner confirmation",PrimeAccessPolicy.hasModule("deputy_admin",true,selected,"game"));
  assertTrue("Warehouse Operator can request warehouse access",PrimeAccessPolicy.hasModule("warehouse",true,selected,"warehouse"));
  assertFalse("Warehouse Operator cannot request payments",PrimeAccessPolicy.hasModule("warehouse",true,selected,"payments"));
  assertTrue("Warehouse Supervisor can request warehouse access",PrimeAccessPolicy.hasModule("department_supervisor",true,selected,"warehouse","warehouse"));
  assertFalse("Sales Supervisor cannot request warehouse access",PrimeAccessPolicy.hasModule("department_supervisor",true,selected,"warehouse","sales"));
  assertFalse("Sales Supervisor cannot request expenses",PrimeAccessPolicy.hasModule("department_supervisor",true,selected,"expenses","sales"));
  assertTrue("Finance Supervisor can request expense access",PrimeAccessPolicy.hasModule("department_supervisor",true,selected,"expenses","finance"));
  assertFalse("Unconfirmed profile never receives module access from a request",PrimeAccessPolicy.hasModule("staff",false,selected,"customers"));
 }

 @Test public void rankRequestsDoNotGrantExtraBusinessModules(){
  Set<String> reportOnly=set("reports");
  assertTrue(PrimeAccessPolicy.canOpenSection("admin",true,reportOnly,"rank-requests"));
  assertFalse("Opening Rank Requests must not grant cash memo access",PrimeAccessPolicy.hasModule("admin",true,reportOnly,"cash_memos"));
  assertTrue(PrimeAccessPolicy.canOpenSection("owner_assistant",true,reportOnly,"rank-requests"));
  assertFalse("Assistant request visibility remains read-only",PrimeAccessPolicy.hasModule("owner_assistant",true,reportOnly,"expenses"));
  for(String role:Arrays.asList("senior_operations_executive","department_supervisor","staff","warehouse")){
   assertTrue(role,PrimeAccessPolicy.canOpenSection(role,true,set(),"rank-requests"));
   assertFalse(role+" does not gain payment access from rank visibility",PrimeAccessPolicy.hasModule(role,true,set(),"payments"));
  }
  assertFalse("Game Zone is separate from the employee Rank Requests area",PrimeAccessPolicy.canOpenSection("game_only",true,set("game"),"rank-requests"));
 }
 @Test public void businessRecordVisibilityMatchesOwnerApprovedRanks(){
  for(String type:Arrays.asList("customers","products","invoices","payments","expenses","suppliers","stock")){
   assertTrue("Owner sees "+type,PrimeAccessPolicy.canViewBusinessRecords("owner",false,type));
   assertTrue("Main Admin sees "+type,PrimeAccessPolicy.canViewBusinessRecords("admin",true,type));
   assertTrue("Deputy Admin sees "+type,PrimeAccessPolicy.canViewBusinessRecords("deputy_admin",true,type));
  }
  for(String type:Arrays.asList("invoices","payments","cash_memos")){
   assertTrue("Senior may see Cash Menu "+type,PrimeAccessPolicy.canViewBusinessRecords("senior_operations_executive",true,type));
  }
  for(String type:Arrays.asList("customers","products","expenses","suppliers","stock")){
   assertFalse("Senior cannot see "+type,PrimeAccessPolicy.canViewBusinessRecords("senior_operations_executive",true,type));
  }
  for(String role:Arrays.asList("owner_assistant","department_supervisor","staff","warehouse","game_only")){
   assertFalse(role+" cannot see business histories",PrimeAccessPolicy.canViewBusinessRecords(role,true,"invoices"));
  }
  assertFalse("Unconfirmed Admin cannot see record history",PrimeAccessPolicy.canViewBusinessRecords("admin",false,"invoices"));
 }

 @Test public void recordDownloadsAndSharingAreOwnerControlled(){
  assertTrue(PrimeAccessPolicy.canDownloadBusinessRecords("owner",false));
  assertTrue(PrimeAccessPolicy.canDownloadBusinessRecords("admin",true));
  assertTrue(PrimeAccessPolicy.canDownloadBusinessRecords("deputy_admin",true));
  assertFalse(PrimeAccessPolicy.canDownloadBusinessRecords("admin",false));
  assertFalse(PrimeAccessPolicy.canDownloadBusinessRecords("senior_operations_executive",true));
  assertFalse(PrimeAccessPolicy.canDownloadBusinessRecords("staff",true));
  assertTrue("Only Owner can use in-app record sharing",PrimeAccessPolicy.canShareBusinessRecords("owner",true));
  for(String role:Arrays.asList("admin","deputy_admin","senior_operations_executive","staff","warehouse")){
   assertFalse(role+" cannot share business records in-app",PrimeAccessPolicy.canShareBusinessRecords(role,true));
  }
  assertTrue(PrimeAccessPolicy.isBusinessRecordReadOnly("admin",true));
  assertTrue(PrimeAccessPolicy.isBusinessRecordReadOnly("deputy_admin",true));
  assertTrue(PrimeAccessPolicy.isBusinessRecordReadOnly("senior_operations_executive",true));
  assertFalse(PrimeAccessPolicy.isBusinessRecordReadOnly("owner",true));
  assertFalse(PrimeAccessPolicy.isBusinessRecordReadOnly("staff",true));
 }

 @Test public void unknownRolesFailClosed(){
  assertEquals("PENDING",PrimeAccessPolicy.rankCodeForRole("unexpected"));
  assertEquals(-1,PrimeAccessPolicy.rankLevelForRole("unexpected"));
  assertEquals(0,PrimeAccessPolicy.rankScoreForRole("unexpected"));
  assertFalse(PrimeAccessPolicy.hasModule("unexpected",true,set("dashboard"),"dashboard"));
 }
 @Test public void smartInventoryUsesOnlyOwnerApprovedProductPermissions(){
  assertEquals("products",PrimeAccessPolicy.moduleForSection("smart_inventory"));
  assertTrue(PrimeAccessPolicy.canOpenSection("owner",false,set(),"smart_inventory"));
  assertTrue(PrimeAccessPolicy.canOpenSection("warehouse",true,set("products"),"smart_inventory"));
  assertTrue(PrimeAccessPolicy.canOpenSection("staff",true,set("products"),"smart_inventory"));
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",false,set(),"smart_inventory"));
  assertFalse(PrimeAccessPolicy.canOpenSection("game_only",false,set(),"smart_inventory"));
 }

}
