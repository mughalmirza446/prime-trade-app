package com.primetrade.official;
import org.junit.Test;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
public final class PrimeAccessPolicyTest {
 @Test public void gameOnlySeesOnlyGamePages(){
  Set<String> p=new HashSet<>(Arrays.asList("game"));
  for(String s:Arrays.asList("game","game_snake","game_settings","game_files","game_notifications"))assertTrue(s,PrimeAccessPolicy.canOpenSection("game_only",true,p,s));
  for(String s:Arrays.asList("dashboard","customers","products","invoices","payments","expenses","warehouse","suppliers","reports","profile","settings","notifications"))assertFalse(s,PrimeAccessPolicy.canOpenSection("game_only",true,p,s));
 }
 @Test public void employeeNeedsOwnerConfirmationAndExactModule(){
  Set<String> p=new HashSet<>(Arrays.asList("dashboard","cash_memos"));
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",false,p,"dashboard"));
  assertTrue(PrimeAccessPolicy.canOpenSection("staff",true,p,"dashboard"));
  assertTrue(PrimeAccessPolicy.canOpenSection("staff",true,p,"invoices"));
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",true,p,"customers"));
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",true,p,"suppliers"));
  assertTrue(PrimeAccessPolicy.canOpenSection("staff",true,p,"notifications"));
 }
 @Test public void alertsRequireAnApprovedBusinessModule(){
  Set<String> none=new HashSet<>();
  assertFalse(PrimeAccessPolicy.canSeeBusinessNotifications("warehouse",true,none));
  assertFalse(PrimeAccessPolicy.canSeeBusinessNotifications("staff",false,new HashSet<>(Arrays.asList("payments"))));
  assertTrue(PrimeAccessPolicy.canSeeBusinessNotifications("staff",true,new HashSet<>(Arrays.asList("payments"))));
  assertTrue(PrimeAccessPolicy.canSeeBusinessNotifications("owner",true,none));
 }

 @Test public void adminAlwaysRetainsAppSettingsAndSignedUpdateAccess(){
  Set<String> none=new HashSet<>();
  assertTrue(PrimeAccessPolicy.canOpenSection("admin",false,none,"settings"));
  assertTrue(PrimeAccessPolicy.hasModule("admin",false,none,"settings"));
  assertFalse("App Settings must not grant business data access",
          PrimeAccessPolicy.canOpenSection("admin",true,none,"customers"));
  assertFalse(PrimeAccessPolicy.hasModule("admin",true,none,"payments"));
 }
 @Test public void staffCannotOpenSettingsWithoutTheAdminRole(){
  Set<String> p=new HashSet<>(Arrays.asList("settings"));
  assertFalse(PrimeAccessPolicy.canOpenSection("staff",true,p,"settings"));
  assertFalse(PrimeAccessPolicy.hasModule("staff",true,p,"settings"));
 }
 @Test public void ownerRetainsFullWorkspace(){
  Set<String> none=new HashSet<>();
  assertTrue(PrimeAccessPolicy.canOpenSection("owner",true,none,"dashboard"));
  assertTrue(PrimeAccessPolicy.canOpenSection("owner",true,none,"settings"));
  assertTrue(PrimeAccessPolicy.canOpenSection("owner",true,none,"notifications"));
 }
}
