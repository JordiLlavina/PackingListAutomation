# Technology stacks and security for rebuilding a small Spanish leather-goods brand's e-commerce site with AI coding assistants (state: December 2026)

> **Method caveat that applies to every section.** In this session direct page fetches were blocked by the network allowlist (www.shopify.com, help.shopify.com, patchstack.com and www.corewebvitals.io all failed to resolve), so **no primary page was read in full**. Every finding below comes from web-search result summaries of the linked pages. Numbers attributed to an official page (Shopify, Stripe, Figma, PCI SSC) are what the search summary reported from that page, not something I read on it. Where several blog URLs came back in one result set, the link given is the one the summary attributed the claim to, or the most likely one; treat blog attributions as approximate. Prices must be re-checked on the vendor page before any decision.

## 1. Comparison of the main options (pricing, fees, security/PCI responsibility, patch burden, hosting)

### Takeaway
For a catalogue of tens to a few hundred products run by one technical person, hosted Shopify with a Liquid theme is the option where the vendor carries the most security, PCI and patching work, at roughly €24-32/month plus about 2% + €0.25 per card order. Every self-hosted or headless alternative moves hosting, patching and part of PCI scope back onto that one person; the no-code builders are cheaper to run but either lack native commerce (Framer, Figma Sites) or have weaker Spanish payment and ERP integration.

### Cited Findings

**(a) Shopify with a custom Liquid theme (Online Store 2.0 / Horizon)**
- Shopify's Irish pricing page lists Basic at €32/month billed monthly or €24/month billed yearly; a Spanish comparison site (updated September 2026) says the same €32/€24 applies in Spain — [Shopify IE pricing](https://shopify.com/ie/pricing); [m8d.io](https://m8d.io/shopify-precios/)
- The same Irish page lists Basic online card rates with Shopify Payments of 2% + €0.25 (excl. VAT), in-person 1.7% + €0.00, and Bizum at 2% + €0.25; a 2% extra Shopify fee applies on Basic only when a non-Shopify payment provider is used; no setup fees — [Shopify IE pricing](https://shopify.com/ie/pricing)
- A Spanish-language blog gives 2.9% + €0.25 for Basic online, but its table is labelled for US merchants — [Trueprofit](https://trueprofit.io/es/blog/shopify-payment-fees); contradicted for the EU by [Shopify IE pricing](https://shopify.com/ie/pricing)
- A Liquid theme costs $0-$420 once, with maintenance handled by Shopify and the theme studio (agency blog) — [Fudge: headless Shopify decision guide](https://www.fudge.ai/blog/headless-shopify-hydrogen/)
- Shopify states it is certified PCI DSS Level 1 and that the certification extends by default to all stores on the platform; its checkout-compliance post says merchants need no additional work to meet PCI DSS v4 for the managed checkout, while merchants adding custom scripts outside the managed checkout have more work — [Shopify security](https://shopify.com/security); [Shopify PCI DSS blog](https://www.shopify.com/blog/pci-dss); [Shopify partners: checkout compliance](https://www.shopify.com/partners/blog/checkout-compliance)

**(b) Shopify headless (Hydrogen / Storefront API)**
- Hydrogen and Oxygen hosting carry no extra charge on paid Shopify plans; the real cost is labour — [Fudge](https://www.fudge.ai/blog/headless-shopify-hydrogen/)
- Agency estimates: headless is roughly 3-5x the cost of a native theme build plus ongoing maintenance several times higher, because the merchant owns the framework, CMS and integrations — [Taylor Sicard: Shopify headless cost](https://taylorsicard.com/blog/shopify-headless-cost); [eSEOspace: Liquid vs Hydrogen 2026](https://eseospace.com/blog/shopify-liquid-vs-hydrogen/)
- Agency rule of thumb: headless pays back above roughly $5M revenue with a concrete reason; for 80% of brands under $10M/year, optimise the Liquid theme first — [Taylor Sicard: headless vs native](https://taylorsicard.com/blog/headless-vs-native-shopify); [Ask Phill: the honest 2026 Hydrogen assessment](https://askphill.com/blogs/blog/headless-e-commerce-shopify-hydrogen-and-oxygen)
- Horizon is described as having "quietly closed most of the gap that made headless necessary"; app blocks do not render automatically on a headless storefront; checkout stays on Shopify either way — [Ask Phill](https://askphill.com/blogs/blog/headless-e-commerce-shopify-hydrogen-and-oxygen); [Fudge](https://www.fudge.ai/blog/headless-shopify-hydrogen/)
- In a June 2026 developer preview Shopify made Hydrogen framework-agnostic (it can run on Next.js) with built-in agent skills; the stable release is still React Router-based — [Dango Digital](https://dango.digital/blog/shopify-rebuilt-hydrogen-again-what-shopify-s-latest-announcement-means-for-brands); [Gencer Karakaya](https://gencerkarakaya.com/blog/shopify-agent-first-platform-hydrogen-any-stack)

**(c) WordPress + WooCommerce with a new theme**
- Annual running-cost estimates (all from hosts/agencies with an interest): $500-$3,000+, $1,800-$15,000+, and $1,500-$18,000 per year — [Seahawk](https://seahawkmedia.com/woocommerce/woocommerce-cost/); [Presta](https://wearepresta.com/woocommerce-pricing-2026-the-complete-cost-breakdown-guide/); [Hostinger](https://www.hostinger.com/uk/tutorials/woocommerce-pricing)
- Line items: shared hosting $3-25/month; premium plugins $100-$500/year; security plugins $99-$200/year; professional maintenance $50-150/month; payment fees 1.4%-2.9% — [Hostinger](https://www.hostinger.com/uk/tutorials/woocommerce-pricing); [Seahawk](https://seahawkmedia.com/woocommerce/woocommerce-cost/)
- WordPress, WooCommerce and PHP updates can each break a plugin, making compatibility upkeep an unbudgeted labour cost — [Presta](https://wearepresta.com/woocommerce-pricing-2026-9-real-costs-store-owners-must-budget-for/)
- WooCommerce charges no platform transaction fee of its own (inferred from the fee line items above being gateway fees only) — [Seahawk](https://seahawkmedia.com/woocommerce/woocommerce-cost/)

**(d) Open-source / headless commerce (Medusa, Saleor, Vendure)**
- Medusa Cloud: Develop from $29/month, Launch from $99, Scale from $299, Enterprise custom — [Build with Matija](https://www.buildwithmatija.com/blog/medusajs-pricing-cloud-self-host-costs-2026); [Medusa cloud plans comparison](https://medusajs.com/blog/cloud-plans-comparison/)
- Medusa self-hosting infrastructure estimates conflict: roughly $35-$106/month in one guide versus $2,400-$7,200/year in a competitor's article — [Build with Matija](https://www.buildwithmatija.com/blog/medusajs-pricing-cloud-self-host-costs-2026); [Swell (competitor)](https://www.swell.is/content/medusa-pricing)
- Saleor Cloud: reported as $159-$500/month in a January 2026 article and as quote-based for production in a May 2026 article by the same competitor; another source says pricing scales with GMV — [Swell](https://www.swell.is/content/best-saleor-alternatives-competitors); [Gappsy](https://gappsy.com/compare/medusa-vs-saleor/)
- Vendure: open-source core, free to self-host with no runtime fee; its managed cloud was still in a paid design-partner phase without public pricing — [rfp.wiki Medusa vs Vendure](https://www.rfp.wiki/retail-ecommerce/digital-commerce-platforms/medusa/vendure)

**(e) Static/Jamstack front end + hosted checkout**
- Snipcart: 2% per transaction on top of gateway fees; the low-volume minimum is reported inconsistently ($10/month in one source, $20/month for accounts under $1,000 monthly sales in others) — [MakerStack review](https://makerstack.co/reviews/snipcart-review/); [Toolradar](https://toolradar.com/tools/snipcart/pricing)
- Stripe standard pricing: 1.5% + €0.25 for standard EEA cards, 1.9% + €0.25 for premium EEA cards (support page dates from the April 2023 change; no newer figure found) — [Stripe support: EEA pricing updates](https://support.stripe.com/questions/pricing-updates-for-businesses-based-in-the-european-economic-area-(eea)); [Stripe BE pricing](https://stripe.com/en-be/payments/pricing)
- Shopify Starter as a cheap headless back end is unclear: Shopify's Starter page describes product links for social/messaging; community replies conflict on whether the Storefront API / Headless channel is available on Starter (one says the Headless channel needs at least Basic; another describes a Custom App token workaround, unverified). The "$5" price in threads is USD — [Shopify Starter plan help](https://help.shopify.com/en/manual/intro-to-shopify/pricing-plans/plans-features/shopify-starter-plan?locale=en); [community thread 1](https://community.shopify.com/t/starter-plan-as-headless-cms/579455); [community thread 2](https://community.shopify.com/t/make-the-headless-app-available-on-the-starter-plan-5-is-it-possible/630935)

**(f) No-code builders**
- Webflow: a May 2026 pricing restructure is reported; Ecommerce plans from $29/month; one third-party table lists 0% Webflow transaction fee on Ecommerce site plans (unconfirmed against Webflow's page) — [Appsrow](https://www.appsrow.com/post/webflow-pricing-2026-complete-guide-to-plans-costs-and-comparisons); [Tech.co](https://tech.co/website-builders/webflow-pricing)
- Framer: no built-in e-commerce; general plans reported as Basic $10, Pro $30, Scale $100/month — [Squarespace blog (competitor)](https://www.squarespace.com/blog/framer-alternatives); [CompareTiers](https://comparetiers.com/blog/best-website-builder-pricing)
- Squarespace Business is reported to charge 3% on top of processor fees — [LitExtension](https://litextension.com/blog/webflow-vs-squarespace)
- Wix: e-commerce plans from about $29/month (another source: $19-$159/month billed yearly); no Wix transaction fee, processor fees apply — [Expert Market](https://www.expertmarket.com/uk/wix-pricing-costs-and-hidden-fees); [Elementor](https://elementor.com/blog/website-builders-ecommerce/)

### Inferences
- Worked example for a small brand at €5,000/month online sales, 60 orders: Shopify Basic yearly ≈ €24 + (2% × 5,000 + 60 × €0.25) = €24 + €115 = about €139/month all-in. A Stripe-based self-built store pays 1.5% + €0.25 = €90/month in fees plus hosting; the fee difference (~€25/month at this volume) is far smaller than the value of the security and maintenance work Shopify absorbs.
- Responsibility split, summarised: (a) vendor owns hosting, patching, checkout PCI; merchant owns theme code and installed apps. (b) same back end, but merchant also owns a front-end app and its dependencies. (c) merchant owns everything except the card form if a hosted gateway is used. (d) merchant owns back end, database, front end and updates (less with Medusa Cloud). (e) merchant owns a static site; payment provider owns the card page. (f) vendor owns everything; merchant owns content.
- Options (b) and (d) are designed for teams; with one maintainer they multiply the number of moving parts without a corresponding benefit at this catalogue size.

### Gaps
- Shopify's Spanish pricing page could not be opened; the EUR figures are from the Irish page plus a secondary Spanish site. Grow/Advanced plan prices in EUR were not retrieved.
- No official Webflow, Framer, Squarespace, Wix or Snipcart pricing page was read; all figures are third-party.
- commercetools-class enterprise platforms were not researched (out of scale for this brand).
- No source gave maintenance hours per month for a small WooCommerce store.

## 2. Figma's role in 2026 (Sites, Make, Dev Mode, MCP server) and whether it is needed

### Takeaway
Figma is a design and hand-off step, not a production store: Figma Sites has no native products, cart, payments or order management. Claude Code can read Figma files through the official Figma MCP server and generate matching code, but Figma itself says accuracy depends on a clean design system; Figma is optional when the AI builds directly in code.

### Cited Findings
- Figma Sites lacks native commerce: no built-in products, carts, payments or order management, so selling requires an external embedded checkout — [Brix Templates: Figma Sites vs Webflow](https://brixtemplates.com/blog/figma-sites-vs-webflow); [Pixpa (competitor)](https://www.pixpa.com/blog/best-figma-sites-alternatives)
- Figma Sites' CMS reached public beta in November 2025; community threads still report gaps (CMS fields cannot bind video, breakpoint variants in components do not adapt, no subfolder URL structures) — [Pixpa](https://www.pixpa.com/blog/best-figma-sites-alternatives); [Figma forum: CMS feature requests](https://forum.figma.com/suggest-a-feature-11/cms-feature-requests-48783); [Figma forum: shortcomings](https://forum.figma.com/share-your-feedback-26/figma-site-shortcomings-45292)
- The recommended Claude Code setup is the Figma Plugin, which bundles MCP settings and Agent Skills; a remote server at mcp.figma.com/mcp works without the desktop app, while the desktop server needs a Full or Dev seat on a paid or Education plan — [Figma mcp-server-guide](https://github.com/figma/mcp-server-guide); [Figma Help: MCP server](https://help.figma.com/hc/en-us/sections/39166717350935-Figma-MCP-server)
- Through the MCP server Claude Code reads components and design tokens so generated code matches the Figma design — [Figma: Claude Code for designers](https://www.figma.com/resource-library/claude-code-for-designers/)
- Figma's own material says the MCP cannot understand why a design decision was made, replace judgement, or "guarantee accurate code if your design system is messy or inconsistent" — [Figma: MCP for designers](https://www.figma.com/resource-library/mcp-for-designers/)
- Code-to-design (February 2026): the generate_figma_design tool is Claude Code-only and remote-MCP-only; users reported it not appearing until old connector instances were removed — [Builder.io](https://www.builder.io/blog/claude-code-to-figma); [Figma forum](https://forum.figma.com/report-a-problem-6/generate-figma-design-not-available-in-claude-code-connector-51173)
- Pricing: Organization annual rates of $55/month Full seat (3,500 AI credits) and $25/month Dev seat (500 credits); a third-party page gives Professional monthly rates of $16 Full (3,000 credits), $12 Dev, $3 Collab. A Full seat includes Figma Design, Dev Mode, Slides, FigJam and Figma Sites; Dev seats are not listed as getting Sites — [Figma pricing](https://www.figma.com/pricing/); [TechBloat](https://www.techbloat.com/software/figma-make/)
- Figma Make uses AI credits with daily and monthly limits on lower seats; a forum thread complains the credit limits are "not feasible" — [Figma Make credit question](https://forum.figma.com/ask-the-community-7/figma-make-credit-question-43168/index2.html); [Figma forum: credit limits](https://forum.figma.com/share-your-feedback-26/figma-make-ai-credit-limits-not-feasible-51713/index4.html)

### Inferences
- For a single-person team, Figma earns its place only if someone actually designs there (brand designer, mood boards, page layouts to approve before coding). If nobody does, a workflow of reference screenshots + AI building directly in the theme + preview links for approval removes a tool and a seat cost.
- If Figma is used, one Full seat on Professional (about $16/month) is enough; the MCP server then lets Claude Code read frames rather than guess from screenshots.

### Gaps
- No independent 2026 benchmark of Figma-MCP design-to-code fidelity was found; available material is vendor or agency content.
- Figma Sites production details (hosting limits, custom domains) and MCP rate limits were not found.
- Which Figma plan tier includes the MCP server was not clear from the pricing snippet.

## 3. Which stacks AI coding assistants handle best, and what practitioners report

### Takeaway
Both Shopify Liquid themes and React/TypeScript storefronts are well supported by Claude Code, and Shopify ships official agent tooling (Dev MCP server, AI Toolkit with Liquid validation). Practitioner sources split on which is better and no independent head-to-head benchmark exists; independent research shows AI-written code needs security scanning regardless of stack.

### Cited Findings
- Shopify's Dev MCP server is local, needs no authentication, requires Node.js 18+, and installs in Claude Code with `claude mcp add --transport stdio shopify-dev-mcp -- npx -y @shopify/dev-mcp@latest`; its `learn_shopify_api` tool teaches the model the supported APIs — [Shopify Dev MCP docs](https://www.shopify.dev/docs/apps/build/devmcp)
- The Shopify AI Toolkit includes Liquid validation that checks templates against Shopify's theme rules, and a plugin route bundles skills for Claude Code — [Shopify AI Toolkit](https://shopify.dev/docs/apps/build/ai-toolkit); [Fudge setup guide](https://www.fudge.ai/guides/shopify-ai-toolkit-claude-code-setup/)
- Storefront MCP is a different thing: the shopper-facing server for AI shopping agents, run by Shopify; Hydrogen on Oxygen gained support in December 2025 — [Hydrogen December 2025 update](https://hydrogen.shopify.dev/update/december-2025); [Identixweb](https://www.identixweb.com/shopify-mcp-server-explained/)
- A third-party page names the package `@anthropic-ai/shopify-dev-mcp`, which conflicts with Shopify's docs — [Tenten](https://tenten.co/shopifymcp/docs/mcp-resources/official-mcp-servers); contradicted by [Shopify Dev MCP docs](https://www.shopify.dev/docs/apps/build/devmcp)
- Pro-Hydrogen view (agencies): the Claude Code workflow "works significantly better" in Hydrogen; Liquid's monolithic files and lack of static typing cause more hallucination, while TypeScript and ESLint give the agent automated checks — [We Can Fly: AI-assisted Hydrogen workflow](https://wecanflyagency.com/blog/ai-assisted-shopify-hydrogen-workflow); [Tenten: Liquid to Hydrogen](https://shopify.tenten.co/converting-a-shopify-liquid-theme-to-headless-hydrogen-with-vibe-coding-claude-code-a-complete-guide)
- Pro-Liquid view: an agent reads the whole theme, refactors sections in parallel, runs `shopify theme dev` and fixes errors; agents produce Liquid as fast as Hydrogen components for many cases, and some teams are migrating back from Hydrogen to Liquid — [Let's Talk Shop: Claude Code for Shopify](https://www.letstalkshop.com/blog/claude-code-for-shopify-development); [Weaverse: vibe coding a Hydrogen storefront](https://weaverse.io/blogs/vibe-coding-shopify-hydrogen-storefront-2026)
- Veracode's GenAI Code Security Report: about 45% of AI-generated code samples failed security tests (100+ LLMs, 80 tasks); the 2026 update shows a roughly 55% pass rate, flat over time, with cross-site scripting failing 85% of the time — [Help Net Security](https://www.helpnetsecurity.com/2025/08/07/create-ai-code-security-risks/); [Veracode 2026 infographic](https://www.veracode.com/wp-content/uploads/2026-GenAI-Report-Infographic.pdf)
- A scan of about 1,400 apps built on vibe-coding platforms found 2,038 highly critical vulnerabilities and 400+ leaked secrets; 74 CVEs tied to AI coding tools were tracked through March 2026 — [CSA research note](https://labs.cloudsecurityalliance.org/research/csa-research-note-ai-generated-code-vulnerability-surge-2026/)
- Counterpoint: a December 2025 study found the agentic tools it tested produced no exploitable SQL injection or XSS in its sample — [CSA research note, April 2026](https://labs.cloudsecurityalliance.org/wp-content/uploads/2026/04/CSA_research_note_ai_codegen_vulnerability_debt_20260406-csa-styled.pdf)
- Hardcoded credentials left as placeholders are a recurring AI-code flaw — [VibeGuard paper](https://arxiv.org/html/2604.01052)

### Inferences
- The AI-code risk findings concern code that handles input, auth and data. A Shopify Liquid theme has almost none of that surface (no database, no auth, no payment code written by the merchant), so the same AI error rate produces far fewer exploitable flaws than in a self-built back end (options c-custom, d, e with custom API routes).
- Liquid's weakness for agents (no type checker) is partly offset by Shopify's theme-check/Liquid validation and by `shopify theme dev` previews, which give the agent a feedback loop.
- The "works better in Hydrogen" claims come from agencies that sell Hydrogen builds; treat as interested.

### Gaps
- No independent benchmark comparing Claude Code output quality on Liquid versus Next.js/Hydrogen/Astro.
- No practitioner write-up specifically about maintaining an AI-built storefront over a year or more was found.
- Nothing found on AI tooling for Medusa/Saleor/Vendure or on Astro specifically.

## 4. Security: WordPress/WooCommerce versus SaaS versus static, and what "secure" requires for a self-built storefront

### Takeaway
WordPress risk is concentrated in plugins (91% of new vulnerabilities in 2025) and is exploited within hours, which is a poor fit for a one-person team; Shopify moves the checkout and platform into a PCI DSS Level 1 vendor scope. A self-built storefront can stay in the lightest PCI category (SAQ A) only by fully outsourcing card capture and by being able to attest that its site is not susceptible to script attacks.

### Cited Findings
- Patchstack's 2026 report (as relayed by secondary coverage): 11,334 new vulnerabilities in the WordPress ecosystem in 2025, up 42%; 2024 had 7,966 — [Patchstack whitepaper](https://patchstack.com/whitepaper/state-of-wordpress-security-in-2026/); [Search Engine Journal](https://www.searchenginejournal.com/report-shows-wordpress-sites-are-getting-hacked-at-faster-rate/568510/); [Colorlib](https://colorlib.com/wp/wordpress-hacking-statistics/)
- 91% of the new vulnerabilities were in plugins and 9% in themes; only six were in WordPress core, all low risk — [dev.to summary of the report](https://dev.to/cifi/43-wordpress-security-data-points-that-should-change-how-you-build-sites-in-2026-fjl)
- Highly exploitable vulnerabilities rose 113% year on year; the weighted median time to first mass exploitation was five hours — [Search Engine Journal](https://www.searchenginejournal.com/report-shows-wordpress-sites-are-getting-hacked-at-faster-rate/568510/)
- Sources conflict on the dominant vulnerability type: Broken Access Control as most exploited versus XSS as the largest category at 47.7% (probably "most exploited" versus "most common") — [Search Engine World](https://www.searchengineworld.com/wordpress-security-in-2026-what-the-data-says-and-what-you-must-do); [Colorlib](https://colorlib.com/wp/wordpress-hacking-statistics/)
- Wordfence: vulnerabilities disclosed in 2024 rose 68% over 2023; Q4 2025 had 2,213 published vulnerabilities (+19.2% on the previous quarter), most exploitable without authentication — [Wordfence 2024 annual report](https://www.wordfence.com/blog/2025/04/2024-annual-wordpress-security-report-by-wordfence/); [Wordfence Q4 2025](https://www.wordfence.com/blog/2026/02/quarterly-wordpress-threat-intelligence-report-q4-2025/)
- Wordfence documented a 2025 campaign against WooCommerce stores in which a rogue plugin hid multi-tier credit-card skimmers in fake PNG files — [Wordfence](https://www.wordfence.com/blog/2025/10/rogue-wordpress-plugin-conceals-multi-tiered-credit-card-skimmers-in-fake-png-files/)
- Shopify: PCI DSS Level 1, extending to all stores; Shopify Payments automatically authenticates with 3D Secure where SCA is required — [Shopify security](https://shopify.com/security); [Shopify payment security blog](https://www.shopify.com/il/blog/payment-security)
- PCI DSS v4.0.1 SAQ A (effective 31 March 2025): requirements 6.4.3 (payment page scripts) and 11.6.1 (tamper detection) were removed from SAQ A, replaced by an eligibility criterion that the merchant "has confirmed that their site is not susceptible to attacks from scripts that could affect the merchant's e-commerce system(s)" — [PCI SSC blog](https://blog.pcisecuritystandards.org/faq-clarifies-new-saq-a-eligibility-criteria-for-e-commerce-merchants); [Adyen SAQ A eligibility](https://docs.adyen.com/development-resources/pci-dss-compliance-guide/saq-a-eligibility)
- How the iframe is created (HTML tag versus provider script) can change eligibility between SAQ A and SAQ A-EP; redirect and fully outsourced pages are the clearest SAQ A cases — [PCI SSC FAQ](https://www.pcisecuritystandards.org/faq/articles/Frequently_Asked_Question/how-is-the-payment-page-determined-for-saq-a-merchants-using-iframe); [PCI SSC FAQ 1588](https://www.pcisecuritystandards.org/faqs/1588/)
- 6.4.3 and 11.6.1 still apply to payment service providers; one vendor calls the SAQ A change "a trap" because the attestation burden remains — [Akamai](https://www.akamai.com/blog/security/pci-dss-v4-0-1-changes-qualify-saq-a); [c/side](https://cside.com/blog/demystifying-the-january-2025-updates-to-pci-dss-saq-a)
- Recommended controls for AI-assisted code: automated security scanning in the workflow, software composition analysis for dependencies, review before release, no hardcoded credentials — [Help Net Security on Veracode](https://www.helpnetsecurity.com/2025/08/07/create-ai-code-security-risks/)

### Inferences
- Concrete checklist for a self-built storefront (options c, d, e), derived from the findings: (1) card data only on a redirect or provider-hosted page/iframe (Stripe Checkout, Redsys redirect) so the merchant never touches PANs; (2) SCA/3DS delegated to the provider; (3) Content-Security-Policy and Subresource Integrity limiting third-party scripts, which is what makes the SAQ A script attestation defensible; (4) HSTS and standard security headers; (5) automated dependency updates and vulnerability alerts; (6) secrets in environment variables, webhook signatures verified; (7) SAST/secret scanning in CI because of the AI-code failure rates in section 3; (8) for WordPress specifically, auto-updates plus a virtual-patching WAF, because a five-hour exploitation window is shorter than a one-person team's response time.
- A static site with a redirect checkout has the smallest attack surface of the self-built options (no server-side code or database to exploit), but still depends on the integrity of its scripts and build pipeline.
- On Shopify the residual risks are admin account takeover (needs 2FA), third-party apps with broad API scopes, and theme-injected scripts; none involve patching servers.

### Gaps
- Sucuri's hacked-website report figures (share of infections by CMS) did not surface in any search; no Sucuri statistic is cited.
- The Patchstack whitepaper itself could not be opened; figures on unpatched-at-disclosure share and hosting-defence effectiveness (a circulating "26% blocked" claim) are unverified and deliberately not used.
- No comparable public breach-rate statistic for Shopify stores was found, so the WordPress-versus-Shopify comparison is structural, not a like-for-like incident rate.
- Shopify's GDPR controller/processor split and EU data residency were not found in the results.

## 5. Payments and operations in Spain (Redsys, Bizum, Stripe, PayPal, Shopify Payments, Klarna, VAT/OSS, Verifactu, shipping)

### Takeaway
Shopify Payments operates in Spain and supports Bizum natively for EUR merchants, so the two payment methods a Spanish shopper expects (cards with 3DS, Bizum) are covered without a bank TPV. Verifactu is not handled natively by Shopify but has App Store apps, and its obligation date has been postponed again, so it should not drive the platform choice.

### Cited Findings
- Bizum is available to eligible Shopify Payments merchants in Spain selling in EUR, with a market that includes Spain; tax ID (DNI/NIE for sole traders) must be on file and the legal name must match the tax record — [Shopify Help: Bizum](https://help.shopify.com/en/manual/payments/shopify-payments/local-payment-methods/bizum)
- Bizum rate on Shopify Basic is listed as 2% + €0.25 on the Irish pricing page — [Shopify IE pricing](https://shopify.com/ie/pricing)
- Third-party Bizum apps exist on the Shopify App Store (Worldline, Mollie, MONEI, Bizum Checkout) — [Worldline-Bizum app](https://apps.shopify.com/worldline-bizum); [MONEI](https://monei.com/bizum-for-shopify/)
- Bizum has more than 27 million users in Spain (commercial source) — [CartDNA](https://cartdna.com/es-mx/resources/blog/spanish-local-payment-methods-dropshipping)
- Redsys is the dominant domestic processor, sold through banks (CaixaBank, BBVA, Santander TPVs); price depends on the agreement with the bank; direct access requires Spanish business registration — [sincomisiones.org Redsys](https://sincomisiones.org/tpv-virtual/tpv-virtual-redsys); [Stripe: payments in Spain](https://stripe.com/it-si/resources/more/payments-in-spain-an-in-depth-guide)
- Bizum via a bank acquirer: commission set by each bank, typical negotiated range 0.5%-0.8% at the low end (vendor estimate, not an official tariff) — [Zunapro](https://www.zunapro.com/spain/es/blog/bizum-metodos-pago-ecommerce)
- Banco de España average merchant discount rate fell from 1.59% in 2002 to 0.38% in Q2 2026 (as cited by a comparison site) — [SumUp](https://www.sumup.com/es-es/tpv-comisiones/)
- Stripe: 1.5% + €0.25 standard EEA cards, 1.9% + €0.25 premium EEA cards — [Stripe support](https://support.stripe.com/questions/pricing-updates-for-businesses-based-in-the-european-economic-area-(eea))
- Stripe's "Bizum Pay" pages describe an in-person contactless wallet launched July 2026, with online support planned but undated — [Stripe: Bizum Pay in Spain](https://stripe.com/es/resources/more/bizum-pay-in-spain)
- Klarna merchant fees in Spain are reported inconsistently (1.9% for instalments on one page; about 0.20% for pay-later on another) — [sincomisiones.org Klarna](https://sincomisiones.org/tpv-virtual/plataformas/klarna); [sincomisiones.org Klarna opinions](https://sincomisiones.org/tpv-virtual/opiniones-klarna)
- Verifactu: legal dates under RDL 15/2025 are 1 January 2027 for companies and 1 July 2027 for the self-employed; Hacienda has since announced a further postponement to October 2028 to align with mandatory e-invoicing, and until that is published the RDL 15/2025 dates remain the ones in force — [Emprendedores](https://emprendedores.es/gestion/aplazamiento-verifactu-2028/); [Holded](https://www.holded.com/es/blog/aplazamiento-verifactu); [B2Brouter](https://www.b2brouter.net/es/verifactu-octubre-2028/)
- One newspaper headline says "octubre de 2027" while other outlets say October 2028 — [Diario de León](https://www.diariodeleon.es/economia/261006/2099460/hacienda-retrasa-verifactu-octubre-2027-hacerlo-coincidir-factura-electronica.html); contradicted by [Holded](https://www.holded.com/es/blog/aplazamiento-verifactu)
- Shopify does not handle Verifactu natively; routes are an App Store app, a connected ERP, or a custom API integration — [Holded: Shopify and Verifactu](https://www.holded.com/es/blog/shopify-verifactu)
- Shopify Verifactu apps: Veri*Factu Connect (free plan with 5 invoices/month; paid tier listed with 5,000 invoices and $0.01 per extra), Easy Verifactu (simplified invoices, automatic sending), Quaderno ($29/month Hobby, also supports WooCommerce) — [Veri*Factu Connect](https://apps.shopify.com/verifactu-connect); [Easy Verifactu](https://apps.shopify.com/easyverifactu?locale=es); [Quaderno](https://apps.shopify.com/quaderno?locale=es)

### Inferences
- Because the company already runs an ERP that issues invoices, the cleanest Verifactu route on any platform is "orders flow to the ERP, the ERP issues the fiscal invoice"; that makes Verifactu platform-neutral as long as the platform has an orders API/webhook (all of a-e do).
- A bank Redsys TPV can be cheaper per transaction than Shopify Payments or Stripe (sub-1% is plausible given the 0.38% average discount rate), but on Shopify Basic a third-party gateway adds a 2% Shopify fee, which cancels the saving. Redsys only pays off on WooCommerce or a self-built store.
- PayPal availability was not specifically confirmed in results but is a standard additional method on all platforms listed (not sourced; see Gaps).

### Gaps
- No official 2026 Redsys or bank tariff was found; TPV virtual fees are negotiated per bank.
- Klarna's official Spanish merchant pricing and its availability via Shopify Payments in Spain were not confirmed.
- PayPal fees in Spain were not researched.
- VAT/OSS: no source was retrieved on how Shopify Tax, WooCommerce or Stripe Tax handle EU OSS destination-rate VAT; this remains unverified.
- Shipping: no results were retrieved for Correos, SEUR, MRW, Packlink or Sendcloud integrations or prices on any platform.
- Whether the October 2028 Verifactu postponement has been published in the BOE as of December 2026 was not confirmed.

## 6. Performance and SEO (Core Web Vitals by platform)

### Takeaway
Real-user data consistently shows Shopify stores passing Core Web Vitals about twice as often as WooCommerce stores on mobile (roughly 76% versus 35-40%), driven mainly by LCP. Headless adds only a modest speed gain over a good theme according to agency sources.

### Cited Findings
- 2025 Web Almanac: share of origins passing all three Core Web Vitals on mobile was 76% Shopify, 50% PrestaShop, 35% Magento, 35% WooCommerce — [Elogic: ecommerce speed statistics 2026](https://elogic.co/blog/ecommerce-website-speed-core-web-vitals-2026/); dataset at [Zenodo](https://zenodo.org/records/23134346)
- An August 2026 snapshot reported by a blog: 76.5% of Shopify sites versus 39.5% of WooCommerce sites pass on mobile; LCP good for 86% of Shopify versus 39% of WooCommerce — [Elogic](https://elogic.co/blog/ecommerce-website-speed-core-web-vitals-2026/)
- A separate tracker reports Shopify with the highest LCP pass rate among CMSs (95% in Q2 2026) and WordPress at 69% — [corewebvitals.io CMS explorer](https://www.corewebvitals.io/state-of-cwv/explorer/technologies/cms/all)
- Wix: 81.2% (August 2026) and 79% (February 2026 ranking) in some sources, 54.8% in another; Squarespace between 61.2% and 71.0%; Duda 86.0% — [Tools8020](https://tools8020.com/blog/website-builder-statistics/); [Stackra](https://stackra.app/blog/cms-platform-performance-benchmarks-2026/)
- Baseline: 55.9% of all tracked origins pass all three CWV in May 2026 CrUX data; platform spread Duda 84.87% versus WordPress 46.28% — [Digital Applied](https://www.digitalapplied.com/blog/core-web-vitals-benchmarks-2026-pass-rate-reference)
- Headless versus theme: the speed benefit is "usually a 5 to 10 point delta", and a poorly built headless store is slower than a good theme — [Ask Phill](https://askphill.com/blogs/blog/headless-e-commerce-shopify-hydrogen-and-oxygen)

### Inferences
- The platform averages describe typical sites, not ceilings: a lean WooCommerce or static Astro site can pass, and a Shopify theme loaded with app scripts can fail. The averages mostly show how hard each platform makes it to stay fast without expert attention, which is what matters for a one-person team.
- A custom, lightweight AI-built Shopify theme with few apps should sit above the Shopify average, since app scripts are the usual cause of Shopify slowdowns (inference, not sourced).

### Gaps
- No reliable mobile CWV pass rates for Webflow, Framer, Astro or Next.js were found.
- The HTTP Archive Technology Report page returned no numbers; all figures are third-party computations from CrUX/HTTP Archive at different dates and do not fully agree (Wix especially).
- No SEO-ranking outcome data by platform was found, only CWV.

## 7. Integration with the internal Java Spring Boot app and ERP

### Takeaway
Shopify's GraphQL Admin API plus webhooks is the supported integration path for stock and orders (REST is legacy since October 2024); it is callable from any language, including Java. The open-source options expose equally good APIs but require the merchant to host them.

### Cited Findings
- Shopify's REST Admin API is "a legacy API as of October 1, 2024"; all apps and integrations should be built on the GraphQL Admin API — [Shopify REST rate limits doc](https://shopify.dev/docs/api/admin-rest/usage/rate-limits); [Shopify partners blog: all in on GraphQL](https://www.shopify.com/partners/blog/all-in-on-graphql)
- GraphQL Admin API is rate-limited by calculated query cost points; REST uses a leaky bucket per app-and-store; exact limits vary by plan — [Shopify GraphQL rate limits](https://www.shopify.com/partners/blog/graphql-rate-limits); [Shopify API limits](https://shopify.dev/docs/api/usage/limits.md)
- New webhooks should be created via GraphQL; webhooks created via REST still deliver JSON (community summary, not an official statement) — [Shopify community thread](https://community.shopify.com/t/rest-api-deprecation-and-webhooks/381683)
- Holded lists "custom API integration" and "connected ERP" as recognised routes for getting Shopify orders into Spanish invoicing — [Holded](https://www.holded.com/es/blog/shopify-verifactu)

### Inferences
- A Spring Boot service can integrate with Shopify with no SDK: an HTTPS webhook endpoint (orders/create, inventory updates, HMAC-verified) plus GraphQL calls over HTTP for stock pushes. Sync jobs need throttling and retry on rate-limit responses.
- Medusa, Saleor and Vendure are API-first by design (REST/GraphQL plus events), and WooCommerce has a REST API with webhooks; integration capability is therefore not a differentiator between options a-d. No-code builders (Webflow, Squarespace, Wix, Framer) are the weak group for ERP stock/order sync (not sourced in this research; see Gaps).

### Gaps
- WooCommerce REST API/webhook documentation did not appear in results; its capabilities are stated from general knowledge only.
- API and webhook capabilities of Webflow, Wix, Squarespace and Snipcart were not researched.
- Whether custom apps and Admin API access are available on Shopify Basic at the needed rate limits was not confirmed from an official page.

## 8. Facts supporting a recommendation for a small EU fashion brand

### Takeaway
The evidence points to Shopify Basic with a custom AI-built Liquid theme (Horizon-era architecture) as the lowest-risk default, with WooCommerce the weakest fit on security for a one-person team and headless/open-source options unjustified at this scale.

### Cited Findings
- Platform cost is predictable: €24-32/month and 2% + €0.25 per card or Bizum order with Shopify Payments — [Shopify IE pricing](https://shopify.com/ie/pricing)
- PCI DSS Level 1 and SCA/3DS are handled by the platform — [Shopify security](https://shopify.com/security); [Shopify payment security blog](https://www.shopify.com/il/blog/payment-security)
- Bizum is native in Shopify Payments for Spanish EUR merchants — [Shopify Help: Bizum](https://help.shopify.com/en/manual/payments/shopify-payments/local-payment-methods/bizum)
- Official agent tooling exists for Claude Code (Dev MCP, AI Toolkit, Liquid validation) — [Shopify Dev MCP docs](https://www.shopify.dev/docs/apps/build/devmcp)
- Shopify stores pass mobile Core Web Vitals about twice as often as WooCommerce stores — [Elogic](https://elogic.co/blog/ecommerce-website-speed-core-web-vitals-2026/)
- 91% of WordPress vulnerabilities are in plugins and mass exploitation starts within a median five hours — [dev.to summary](https://dev.to/cifi/43-wordpress-security-data-points-that-should-change-how-you-build-sites-in-2026-fjl); [Search Engine Journal](https://www.searchenginejournal.com/report-shows-wordpress-sites-are-getting-hacked-at-faster-rate/568510/)
- Agencies that sell headless themselves advise most brands under $5-10M revenue to stay on a Liquid theme — [Taylor Sicard](https://taylorsicard.com/blog/headless-vs-native-shopify); [Ask Phill](https://askphill.com/blogs/blog/headless-e-commerce-shopify-hydrogen-and-oxygen)
- Figma cannot be the production store; it is optional as a design step — [Brix Templates](https://brixtemplates.com/blog/figma-sites-vs-webflow)

### Inferences
- Ranking for this brand, on the evidence gathered: 1) Shopify + custom Liquid theme; 2) static Astro/Next.js front end + Shopify Storefront API or Stripe Checkout, if total design freedom outweighs losing the theme editor and app blocks; 3) WooCommerce, only if existing content/SEO or plugin dependencies make migration too costly, and then with managed hosting and a WAF; 4) Medusa/Saleor/Vendure and Hydrogen, not justified at this size; 5) no-code builders, acceptable only if ERP integration and Bizum are not needed.
- The main costs of choosing Shopify are lock-in (Liquid themes do not port), per-order fees slightly above Stripe/Redsys, and reliance on apps for Verifactu if the ERP does not issue the invoices.
- An AI-built theme should be kept in git with `shopify theme dev` previews and theme-check in CI, and third-party apps kept to a minimum, since apps are both the main performance and the main security variable on Shopify.

### Gaps
- Migration effort and SEO risk of moving from the current WordPress site (URL redirects, content) were not researched.
- No like-for-like total-cost comparison over three years from an independent source was found; the comparison above is assembled from separate vendor figures.
- Sections 5 (OSS VAT, shipping carriers) and 4 (Sucuri) have open gaps that a follow-up with direct access to vendor pages should close before the final decision.
