package com.ahuamiao.adprotection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import li.songe.zadixsource.data.AppInfo;
import li.songe.zadixsource.data.RawSubscription;
import li.songe.zadixsource.data.ResolvedRule;
import li.songe.zadixsource.data.RuleSession;
import li.songe.zadixsource.data.StartupProfile;
import org.junit.Test;

public class StartupSourceProfileTest {
    private static final AppInfo APP = new AppInfo("sample.app", 3, "3", false, false);
    private static final String SOURCE = """
            {
              id: 101, name: 'Sample', version: 90,
              categories: [{key: 7, name: '开屏广告', enable: true}],
              globalGroups: [
                {key: 0, name: '开屏广告-全局', fastQuery: true, order: -10,
                 rules: [{matches: '[text*="跳过"]', excludeMatches: '[text="搜索"]'}]},
                {key: 1, name: '通知提示', rules: [{matches: '[text="关闭"]'}]},
                {key: 2, name: '开屏广告-非法选择器', rules: [{matches: '[inventedAttr=true]'}]},
              ],
              apps: [{id: 'sample.app', groups: [
                {key: 4, name: '开屏广告-应用', activityIds: ['.Opening'],
                 versionCodes: [3], resetMatch: 'app', actionMaximum: 1, actionMaximumKey: 0,
                 rules: [{key: 0, matches: '[vid="skip"]'}, {key: 1, matches: '[desc="跳过"]'}]},
              ]}],
            }
            """;

    @Test public void loadsJson5WithVersionScopeAndOnlyValidStartupGroups() throws IOException {
        var profile = read("[]", "[]", List.of(SOURCE));
        var rules = profile.compile(APP, new RuleSession(() -> 4000L));
        assertEquals("资料来源 #101 v90", profile.description());
        assertEquals(List.of("global", "app", "app"), rules.stream().map(rule -> rule.getType()).toList());
        assertTrue(rules.get(0).getMatchOption().getFastQuery());
        assertTrue(rules.get(1).matchActivity(APP.getId(), "sample.app.Opening"));
        assertFalse(rules.get(1).matchActivity(APP.getId(), "sample.app.Files"));
        assertEquals(1, profile.compile(new AppInfo("sample.app", 4, "4", false, false),
                new RuleSession(() -> 4000L)).size());
        rules.get(1).trigger();
        assertFalse(rules.get(2).getStatus().getOk());
    }

    @Test public void listsRecordedCategoriesSeparatelyFromExecutableOpeningRules() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0},{"id":102,"order":1,"enable":false}],
                 "groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Active',version:1,apps:[
                  {id:'sample.app',groups:[
                    {key:0,name:'开屏广告',versionCodes:[3],rules:[{matches:'[text="跳过"]'}]},
                    {key:1,name:'全屏广告-推广',rules:[{matches:'[text="关闭"]'}]}
                  ]}
                ]}
                """, """
                {id:102,name:'Paused',version:1,apps:[
                  {id:'paused.app',groups:[{key:0,name:'开屏广告',rules:[{matches:'[text="跳过"]'}]}]}
                ]}
                """));
        assertEquals(Set.of("opening", "fullscreen"), profile.getAppCategories().get(APP.getId()));
        assertEquals(Set.of("opening"), profile.getAppCategories().get("paused.app"));
        assertTrue(profile.supportsOpening(APP));
        assertFalse(profile.supportsOpening(new AppInfo(APP.getId(), 4, "4", false, false)));
        assertFalse(profile.supportsOpening(new AppInfo("paused.app", 3, "3", false, false)));
    }

    @Test public void ignoresNonOpeningGroupsWhileRecordingTheirCategories() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0}],"groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Active',version:1,
                 globalGroups:[
                   {key:0,name:'全屏广告-全局默认',rules:[{matches:'[text="全局关闭"]'}]},
                   {key:1,name:'局部广告-全局视频卡片',rules:[{matches:'[text="关闭广告"]'}]},
                   {key:2,name:'开屏广告-全局',rules:[{matches:'[text*="跳过"]'}]}
                 ],
                 apps:[{id:'sample.app',groups:[
                   {key:0,name:'全屏广告-默认',rules:[{matches:'[text="全屏关闭"]'}]},
                   {key:1,name:'局部广告-视频占格',rules:[{matches:'[text="局部关闭"]'}]},
                   {key:2,name:'分段广告-反馈菜单',rules:[{matches:'[text="分段关闭"]'}]},
                   {key:3,name:'开屏广告-应用',rules:[{matches:'[vid="skip"]'}]}
                 ]}]}
                """));
        assertEquals(Set.of("opening", "fullscreen", "partial", "inline"), profile.getAppCategories().get(APP.getId()));
        var session = new RuleSession(() -> 4000L);
        session.foreground(profile, APP, "sample.app.Files", 4000L);
        assertEquals(Set.of("global:2", "app:3"), session.getActiveRules().stream()
                .map(rule -> rule.getType() + ":" + rule.getG().getGroup().getKey())
                .collect(Collectors.toSet()));
        assertTrue(session.opening());
        assertEquals(200, session.nextWake());
    }

    @Test public void supportsUpstreamActionsAndConditions() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0}],"groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Active',version:1,apps:[{id:'sample.app',groups:[
                    {key:0,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'swipe'}]},
                    {key:1,name:'开屏广告',rules:[{matches:'[text="跳过"]',excludeAllMatches:['[text="支付"]']}]},
                    {key:2,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'clickNode'}]},
                    {key:3,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'swipe',
                     swipeArg:{start:{left:'width*0.1',top:'height*0.5'},
                     end:{right:'width*0.1',bottom:'height*0.5'},duration:300}}]},
                    {key:4,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'back'}]},
                    {key:5,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'longClick',
                     position:{x:'width*0.5',y:'height*0.5'}}]},
                    {key:6,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'none'}]},
                    {key:7,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'swipe',
                     swipeArg:{start:{left:'bad'},end:{x:'10%',y:'10%'},duration:300}}]}
                ]}]}
                """));
        var rules = profile.compile(APP, new RuleSession(() -> 4000L));
        assertEquals(6, rules.size());
        assertEquals(Set.of(1, 2, 3, 4, 5, 6), rules.stream()
                .map(rule -> rule.getG().getGroup().getKey()).collect(Collectors.toSet()));
    }

    @Test public void supportsObjectVersionMatchersAndLegacyArrays() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0}],"groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Active',version:1,apps:[{id:'sample.app',groups:[
                    {key:0,name:'开屏广告',versionCode:{minimum:2,maximum:4},rules:[{matches:'[text="跳过"]'}]},
                    {key:1,name:'开屏广告',versionName:{pattern:'^3.*'},rules:[{matches:'[text="关闭"]'}]},
                    {key:2,name:'开屏广告',versionCode:{include:[5]},rules:[{matches:'[text="忽略"]'}]},
                    {key:3,name:'开屏广告',versionCodes:[3],rules:[{matches:'[text="旧版"]'}]}
                ]}]}
                """));
        assertEquals(Set.of(0, 1, 3), keys(profile, APP));
        assertEquals(Set.of(2), keys(profile, new AppInfo("sample.app", 5, "5.2.0", false, false)));
    }

    @Test public void appliesActivityMatchAndAppResetModes() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0}],"groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Active',version:1,apps:[{id:'sample.app',groups:[
                    {key:0,name:'开屏广告',activityIds:['.A','.B'],resetMatch:'activity',
                     actionMaximum:1,rules:[{matches:'[text="A"]'}]},
                    {key:1,name:'开屏广告',activityIds:['.A','.B'],resetMatch:'match',
                     actionMaximum:1,rules:[{matches:'[text="A"]'}]},
                    {key:2,name:'开屏广告',activityIds:['.A','.B'],resetMatch:'app',
                     actionMaximum:1,rules:[{matches:'[text="A"]'}]}
                ]}]}
                """));
        var session = new RuleSession(() -> 4000L);
        session.foreground(profile, APP, "sample.app.A", 4000);
        assertEquals(3, session.getActiveRules().size());
        session.getActiveRules().forEach(ResolvedRule::trigger);
        assertFalse(byKey(session.getActiveRules(), 0).getStatus().getOk());
        assertFalse(byKey(session.getActiveRules(), 1).getStatus().getOk());
        assertFalse(byKey(session.getActiveRules(), 2).getStatus().getOk());

        session.foreground(profile, APP, "sample.app.B", 5000);
        assertTrue(byKey(session.getActiveRules(), 0).getStatus().getOk());
        assertFalse(byKey(session.getActiveRules(), 1).getStatus().getOk());
        assertFalse(byKey(session.getActiveRules(), 2).getStatus().getOk());

        session.foreground(profile, APP, "sample.app.C", 6000);
        assertTrue(session.getActiveRules().isEmpty());
        session.foreground(profile, APP, "sample.app.B", 7000);
        assertTrue(byKey(session.getActiveRules(), 1).getStatus().getOk());
        assertFalse(byKey(session.getActiveRules(), 2).getStatus().getOk());
    }

    @Test public void parsesHorizontalAndVerticalSwipePositions() {
        var source = RawSubscription.Companion.parse("""
                {id:101,name:'Active',version:1,apps:[{id:'sample.app',groups:[
                    {key:0,name:'开屏广告',rules:[{matches:'[text="跳过"]',action:'swipe',
                     swipeArg:{start:{x:'width*0.5',y:'height*0.25'},
                     end:{right:'width*0.1',bottom:'height*0.2'},duration:300}}]}
                ]}]}
                """, true);
        var arg = source.getApps().get(0).getGroups().get(0).getRules().get(0).getSwipeArg();
        assertEquals("width*0.5", arg.getStart().getX());
        assertEquals("height*0.25", arg.getStart().getY());
        assertEquals("width*0.1", arg.getEnd().getRight());
        assertTrue(arg.isValid());
    }

    @Test public void mergesGlobalRuleAppScopeWithGroupApps() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0}],"groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Active',version:1,apps:[],globalGroups:[
                    {key:0,name:'开屏广告',
                     apps:[{id:'sample.app',activityIds:['.Group'],versionCode:{minimum:5}}],
                     rules:[{matches:'[text="跳过"]',
                             apps:[{id:'sample.app',activityIds:['.Rule']}]}]}
                ]}
                """));
        assertFalse(profile.compile(APP, new RuleSession(() -> 4000L)).get(0)
                .matchActivity(APP.getId(), "sample.app.Rule"));
        var app5 = new AppInfo("sample.app", 5, "5.0", false, false);
        var rule = profile.compile(app5, new RuleSession(() -> 4000L)).get(0);
        assertTrue(rule.matchActivity(app5.getId(), "sample.app.Rule"));
        assertFalse(rule.matchActivity(app5.getId(), "sample.app.Group"));
    }

    @Test public void appliesAppGroupCategoryAndGlobalPageOverrides() throws IOException {
        String configs = """
                [
                  {"subsItemId":101,"type":2,"appId":"sample.app","groupKey":4,"enable":true},
                  {"subsItemId":101,"type":3,"groupKey":0,"exclude":"sample.app/sample.app.Files"}
                ]
                """;
        String categories = """
                [{"subsItemId":101,"categoryKey":7,"enable":false}]
                """;
        var profile = read(configs, categories, List.of(SOURCE));
        var session = new RuleSession(() -> 4000L);
        assertEquals(3, profile.compile(APP, session).size());
        assertFalse(profile.compile(APP, session).get(0).matchActivity(APP.getId(), "sample.app.Files"));
        assertEquals(1, read("[]", categories, List.of(SOURCE)).compile(APP, session).size());
        var disabled = read("""
                [{"subsItemId":101,"type":1,"appId":"sample.app","enable":false}]
                """, "[]", List.of(SOURCE));
        assertEquals(1, disabled.compile(APP, session).size());
    }

    @Test public void rejectsMissingOrDuplicateSubscriptionDefinitions() {
        assertThrows(IllegalArgumentException.class, () -> read("[]", "[]", List.of()));
        assertThrows(IllegalArgumentException.class, () -> read("[]", "[]", List.of(SOURCE, SOURCE)));
    }

    @Test public void endsStartupWindowAndClearsWorkOnPause() throws IOException {
        var clock = new AtomicLong(4000);
        var session = new RuleSession(clock::get);
        session.foreground(read("[]", "[]", List.of(SOURCE)), APP, "sample.app.Opening", clock.get());
        assertTrue(session.opening());
        assertEquals(200, session.nextWake());
        clock.addAndGet(15_001);
        assertFalse(session.opening());
        assertEquals(-1, session.nextWake());
        session.clear();
        assertEquals(-1, session.nextWake());
    }

    @Test public void skipsWakeBeyondOpeningLimit() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0}],"groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Delayed',version:1,apps:[{id:'sample.app',groups:[
                  {key:0,name:'开屏广告',matchDelay:20000,rules:[{matches:'[vid="skip"]'}]}
                ]}]}
                """));
        var session = new RuleSession(() -> 4000L);
        session.foreground(profile, APP, "sample.app.Opening", 4000L);
        assertTrue(session.opening());
        assertEquals(20000, session.getActiveRules().get(0).getMatchDelay());
        assertEquals(-1, session.nextWake());
    }

    @Test public void stopsPollingAfterOpeningExpiresAndReopensAfterForegroundReset() {
        var profile = StartupProfile.readSource("""
                {"sources":[{"id":101,"order":0}],"groups":[],"categories":[]}
                """, List.of("""
                {id:101,name:'Active',version:1,apps:[{id:'sample.app',groups:[
                  {key:0,name:'开屏广告',resetMatch:'app',actionMaximum:1,rules:[{matches:'[text="跳过"]'}]},
                  {key:1,name:'全屏广告',rules:[{key:0,matches:'[vid="menu"]'},
                    {key:1,preKeys:[0],matches:'[text="不感兴趣"]'}]}
                ]}]}
                """));
        var clock = new AtomicLong(4000);
        var session = new RuleSession(clock::get);
        session.foreground(profile, APP, "sample.app.A", clock.get());
        assertEquals(1, session.getActiveRules().size());
        assertTrue(session.opening());
        clock.addAndGet(16_000);
        assertFalse(session.opening());
        assertEquals(-1, session.nextWake());
        session.clear();
        session.foreground(profile, APP, "sample.app.A", clock.get());
        assertTrue(session.opening());
        assertEquals(200, session.nextWake());
    }

    @Test public void startsMiniAppOpeningWhenEnteringItsActivityAfterLongHostSession() throws IOException {
        var clock = new AtomicLong(4000);
        var session = new RuleSession(clock::get);
        var profile = read("[]", "[]", List.of(SOURCE));
        session.foreground(profile, APP, "sample.app.Files", clock.get());
        clock.addAndGet(60_000);
        assertFalse(session.opening());
        session.foreground(profile, APP, "sample.app.Opening", 4000);
        assertTrue(session.opening());
        assertEquals(200, session.nextWake());
    }

    private static StartupProfile read(String configs, String categories, List<String> sources) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry("transfer_data.json"));
            String backup = """
                    {"type":"transfer_data","subsItems":[{"id":101,"order":0,"enable":true}],
                     "subsConfigs":%s,"categoryConfigs":%s}
                    """.formatted(configs, categories);
            zip.write(backup.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return StartupProfile.read(new ByteArrayInputStream(buffer.toByteArray()), sources);
    }

    private static Set<Integer> keys(StartupProfile profile, AppInfo app) {
        return profile.compile(app, new RuleSession(() -> 4000L)).stream()
                .map(rule -> rule.getG().getGroup().getKey()).collect(Collectors.toSet());
    }

    private static ResolvedRule byKey(List<ResolvedRule> rules, int key) {
        return rules.stream().filter(rule -> rule.getG().getGroup().getKey() == key)
                .findFirst().orElseThrow();
    }
}
