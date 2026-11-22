# Questions for the lawyer

Prepared 2026-11-22 for a meeting with a lawyer. None of this is legal advice: these are the
questions we need answered before the app is public. The aim: **what protects WeShape Energy, and
what must the app and the report say for that.**

## What we do (for the lawyer)

- **WeShape Energy** is an app (phone and web). A person answers questions about their home (address
  and location, building, energy bills, fuels, roof, garden, animals). We then make a **PDF report**:
  their energy today, the resources at the address (sun, wind, water, biomass, ground) and options
  (solar panels, battery, heat pump, solar water heater, wood/pellet boiler, small wind, micro-hydro,
  biogas, cooking), each with an estimated price, savings, payback and CO₂.
- Figures are **estimates**: from public data (EU PVGIS, Global Wind Atlas, World Bank, etc.), an
  energy expert's reference values, and some **estimates of our own**, marked as such in the report.
- The person can **ask installers for quotes** through the app. Planned business model: installers
  pay us (commission or a fee for qualified leads). During testing, installers are listed for free.
- Users can be anywhere in the world; we start in Romania (Cluj). The team is in Romania.
- The report has a date it was made and is **valid for one year**. People may keep an old PDF or
  never update the app, so the prices, data and rules in it may be out of date.

## 1. Responsibility for the report

1. Can we limit or exclude our liability for decisions people make based on the report (buying a
   heat pump, panels)? What is allowed in Romania and the EU towards **consumers**, and what is not
   (for example gross negligence)?
2. What wording protects us best, and **where** must it be: in the terms of use that people accept
   in the app, on the report itself (first page, last page, every page), or both?
3. Is "estimate, not professional advice; get a quote and a site visit from a qualified installer
   before you decide" enough? What exactly should it say?
4. **The expiry notice** we plan, in red on the last page: when the answers were given, when the
   report was worked out, the data dates, and that after the "valid until" date (one year) prices,
   data and rules may have changed and we take no responsibility for decisions made on it. Is this
   valid and enough? Please check or write the exact wording.
5. Some figures are **our own estimates** (marked "our estimate"), and some rules come from an
   expert's answers. Does marking them protect us? Should the report name the expert or not?
6. When the person's own answers are wrong (wrong bills, wrong roof size), how do we make clear the
   results depend on what they told us?
7. The report mentions **permits and local rules** ("typical requirements, confirm locally"),
   roof safety and fire setbacks. What is our risk if a rule is wrong or has changed, and how do we
   word it?
8. Can we call it an "assessment" or "report", or do words like **"energy audit"** or **"energy
   certificate"** belong to certified auditors in Romania (e.g. certificat de performanță energetică)?
   Which words must we avoid?

## 2. Installers, quotes and money

9. We pass the person's request to installers and plan to be paid by them. What must we **disclose**
   to users (that installers pay us, how they are listed or ranked)?
10. Are we responsible for an installer's work, prices or delays? How do we make clear we are only
    the connection, and what goes into the **contract with installers** (free listing now, paid
    later, removal on request, their liability, their licences and insurance)?
11. Can we show installers as "recommended partners" while they are listed for free?

## 3. Personal data (GDPR)

12. We keep the address, coordinates, energy use and bills, household size, and sign-in data
    (Google/Firebase). What must the **privacy policy** say, and what legal basis do we use?
13. Our services run on **Neon (database), Render (server), Cloudflare R2 (files), Firebase (sign-in)**,
    some outside the EU. Do we need data-processing agreements and anything for transfers outside
    the EU?
14. How long may we keep assessments and reports? Must people be able to delete them, and download
    their data?
15. May we pass the person's contact details and answers to installers, and how do we ask consent?

## 4. Terms, company and other countries

16. Do we need **terms of use** that people accept before the first report? What must be in them?
17. Users outside Romania and the EU: which law applies, and is our protection the same there?
18. What **company form** should we have before we take money from installers, and do we need
    **professional liability insurance**?
19. The data we use (PVGIS, Global Wind Atlas, MapSPAM, ESA CCI, World Bank, Our World in Data) have
    open licences (mostly CC BY). Is naming the sources in the report and the app enough for a
    commercial product?
20. Anything else that protects us that we have not asked?

## What to bring

- A sample report (PDF) and screenshots of the app's questions.
- The list of data sources (`docs/expert/README.md`, the "How it was worked out" notes in the report).
- The planned installer offer (the e-mails sent to companies).
