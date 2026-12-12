package com.scamlens;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController
@RequestMapping("/api")
@CrossOrigin
public class AnalysisController {
 record Request(String jobTitle, String companyName, String companyWebsite, String contactEmail, String jobUrl, String description) {}
 record Result(int riskScore, String riskLevel, String summary, List<String> warningSigns, List<String> positiveSignals, String disclaimer) {}
 @GetMapping("/health") public String health(){ return "ScamLens AI is running"; }
 @PostMapping("/analyze") public Result analyze(@RequestBody Request r) {
  String text = String.join(" ", safe(r.jobTitle()), safe(r.companyName()), safe(r.companyWebsite()), safe(r.contactEmail()), safe(r.jobUrl()), safe(r.description())).toLowerCase(Locale.ROOT);
  String[] flags = {"registration fee","processing fee","security deposit","training fee","pay to apply","guaranteed job","no interview","send otp","bank details","telegram","whatsapp only","refundable fee"};
  List<String> warnings = new ArrayList<>(), positives = new ArrayList<>(); int score=0;
  for(String f:flags) if(text.contains(f)){ score += (f.contains("fee")||f.contains("deposit")||f.contains("otp"))?22:10; warnings.add("Suspicious wording detected: "+f); }
  if(safe(r.companyWebsite()).isBlank()){score+=8;warnings.add("Company website was not provided.");}
  if(safe(r.companyName()).isBlank()){score+=8;warnings.add("Company name is missing.");}
  if(safe(r.jobUrl()).isBlank()){score+=5;warnings.add("Original job-posting URL was not provided.");}
  String email=safe(r.contactEmail()).toLowerCase();
  if(email.endsWith("@gmail.com")||email.endsWith("@yahoo.com")||email.endsWith("@outlook.com")){score+=12;warnings.add("Recruiter uses a free email provider; verify independently.");}
  if(warnings.isEmpty()) positives.add("No configured high-risk phrases were detected.");
  score=Math.min(score,100); String level=score>=60?"HIGH":score>=30?"MEDIUM":"LOW";
  String summary=level.equals("HIGH")?"Multiple warning signs found. Do not pay or share sensitive information until verified.":level.equals("MEDIUM")?"Some details need verification. Contact the company through its official website.":"Few configured warning signs found. This does not prove the job is genuine.";
  return new Result(score,level,summary,warnings,positives,"Rule-based prototype only; not a trained AI model or guarantee. Never share OTPs, passwords, or banking credentials.");
 }
 private String safe(String s){return s==null?"":s;}
}