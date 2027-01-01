package com.codewintage.backend.learning;

import com.codewintage.backend.account.AccountService;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/nano/learning/activity")
public class NanoActivityController {
    private final JdbcTemplate jdbc;
    private final AccountService accounts;
    public NanoActivityController(JdbcTemplate jdbc,AccountService accounts){this.jdbc=jdbc;this.accounts=accounts;}
    public record ZoneInput(@NotBlank @Size(max=64) String timezone){}
    public record Day(LocalDate date,long count,Map<String,Long> activities){}
    public record Activity(String timezone,LocalDate today,long activeDays,long totalActivities,int currentStreak,int longestStreak,List<Day> days){}
    @PostMapping("/timezone")
    Activity timezone(Authentication auth,@Valid @RequestBody ZoneInput input){
        if(!ZoneId.getAvailableZoneIds().contains(input.timezone())||!Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from pg_timezone_names where name=?)",Boolean.class,input.timezone())))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose an IANA time zone");
        jdbc.update("update accounts set learning_timezone=? where id=?",input.timezone(),accounts.profile(auth.getName()).id());
        return own(auth);
    }
    @GetMapping
    Activity own(Authentication auth){
        UUID student=accounts.profile(auth.getName()).id();
        String zone=jdbc.queryForObject("select learning_timezone from accounts where id=?",String.class,student);
        LocalDate today=LocalDate.now(ZoneId.of(zone));
        var grouped=new TreeMap<LocalDate,Map<String,Long>>();
        jdbc.query("select timezone(?,occurred_at)::date as day,kind,count(*) as amount from nano_activity where student_id=? group by 1,2 order by 1",
            (org.springframework.jdbc.core.RowCallbackHandler)r->grouped.computeIfAbsent(r.getObject("day",LocalDate.class),k->new TreeMap<>()).put(r.getString("kind"),r.getLong("amount")),zone,student);
        grouped.tailMap(today,false).clear();
        int longest=0,streak=0;
        LocalDate previous=null;
        for(LocalDate day:grouped.keySet()){
            streak=previous!=null&&day.equals(previous.plusDays(1))?streak+1:1;
            longest=Math.max(longest,streak);previous=day;
        }
        int current=previous!=null&&!previous.isBefore(today.minusDays(1))?streak:0;
        var days=new ArrayList<Day>();
        for(LocalDate d=today.minusDays(364);!d.isAfter(today);d=d.plusDays(1)){
            var kinds=grouped.getOrDefault(d,Map.of());days.add(new Day(d,kinds.values().stream().mapToLong(Long::longValue).sum(),kinds));
        }
        long total=grouped.values().stream().flatMap(m->m.values().stream()).mapToLong(Long::longValue).sum();
        return new Activity(zone,today,grouped.size(),total,current,longest,days);
    }
}
