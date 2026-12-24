package com.primetrade.official;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class BusinessHealthFollowUpSmokeTest {
    private static boolean containsText(View view,String expected) {
        if(view instanceof TextView && expected.contentEquals(((TextView)view).getText()))return true;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),expected))return true;
        }
        return false;
    }

    private static JSONObject snapshot(boolean canCreate) throws Exception {
        JSONObject alert=new JSONObject();
        alert.put("id","inventory-reorder");
        alert.put("title","Reorder threshold reached");
        alert.put("message","Two items are below their configured reorder levels.");
        alert.put("next_step","Review supplier availability before ordering.");
        alert.put("section","warehouse");
        alert.put("severity","medium");
        alert.put("category","inventory");
        return new JSONObject().put("ok",true)
                .put("summary",new JSONObject().put("actions_required",1))
                .put("permissions",new JSONObject().put("can_create_followup_task",canCreate))
                .put("alerts",new JSONArray().put(alert));
    }

    @Test public void onlyAuthorizedOperationsManagersSeeCreateTaskAction() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        PrimeBusinessHealthView.Actions actions=new PrimeBusinessHealthView.Actions(){
            @Override public void refresh(){}
            @Override public void openSection(String section){}
            @Override public void createFollowUp(JSONObject alert){}
        };
        PrimeBusinessHealthView managerView=new PrimeBusinessHealthView(context,snapshot(true),actions);
        assertTrue("An authorized manager should see the alert-to-task action",containsText(managerView,"TASK +"));
        PrimeBusinessHealthView employeeView=new PrimeBusinessHealthView(context,snapshot(false),actions);
        assertFalse("A non-manager must not see task assignment controls",containsText(employeeView,"TASK +"));
    }
}
