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

 @Test public void branchAdminAndDeputyCannotReceiveGameOrSecuritySettings(){
  Set<String> allBranchModules=set("dashboard","customers","products","warehouse","cash_memos","payments","expenses","reports","game");
  assertTrue(PrimeAccessPolicy.canOpenSection("admin",true,allBranchModules,"customers"));
  assertTrue(PrimeAccessPolicy.canOpenSection("deputy_admin",true,allBranchModules,"payments"));
  assertFalse(PrimeAccessPolicy.canOpenSection("admin",true,allBranchModules,"game"));
  assertFalse(PrimeAccessPolicy.canOpenSection("deputy_admin",true,allBranchModules,"settings"));
  assertFalse(PrimeAccessPolicy.hasModule("admin",true,allBranchModules,"game"));
 }

 @Test public void seniorOperationsHasBroadButBoundedCeiling(){
  Set<String> selected=set("dashboard","customers","products","warehouse","cash_memos","payments","reports","expenses");
  assertTrue(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"invoices"));
  assertTrue(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"warehouse"));
  assertFalse(PrimeAccessPolicy.canOpenSection("senior_operations_executive",true,selected,"expenses"));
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

 @Test public void gameOnlySeesGamePagesAndNotTheEmployeeWorkspace(){
  Set<String> p=set("game");
  for(String section:Arrays.asList("game","game_snake","game_settings","game_files","game_notifications")){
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
  assertFalse("Main Admin cannot gain Game access through a permission request",PrimeAccessPolicy.hasModule("admin",true,selected,"game"));
  assertTrue("Deputy can request a permitted payment module",PrimeAccessPolicy.hasModule("deputy_admin",true,selected,"payments"));
  assertFalse("Deputy cannot request Game Zone",PrimeAccessPolicy.hasModule("deputy_admin",true,selected,"game"));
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
 @Test public void unknownRolesFailClosed(){
  assertEquals("PENDING",PrimeAccessPolicy.rankCodeForRole("unexpected"));
  assertEquals(-1,PrimeAccessPolicy.rankLevelForRole("unexpected"));
  assertEquals(0,PrimeAccessPolicy.rankScoreForRole("unexpected"));
  assertFalse(PrimeAccessPolicy.hasModule("unexpected",true,set("dashboard"),"dashboard"));
 }
}
