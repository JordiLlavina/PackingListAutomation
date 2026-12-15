# Replacing a public WordPress/WooCommerce shop with a new site on another technology: process, migration, risks and AI-assisted workflow (state: December 2026, Spain/EU, small brand)

> Researcher's method note (read before using these notes). All findings come from web search result summaries; I could NOT open the primary pages. `developers.google.com` and `help.shopify.com` are outside this session's allowed network domains (both fetches failed with ENOTFOUND), so Google's and Shopify's documentation is quoted only as it surfaced in search snippets. Where a search summary did not say which of its listed pages a claim came from, I say so and give the candidate URL(s). I did not inspect www.puntotres.es: that it runs WooCommerce, its catalogue size, its payment gateway, its languages and who hosts it are all unverified assumptions from the brief. Items marked "Inference" are my reasoning or general practitioner knowledge, not sourced facts.

## 1. Phases of a from-scratch e-commerce redesign, durations and costs for a small catalogue

### Takeaway
Agency guides converge on about seven phases (discovery, UX, UI, development, content migration, QA, launch) and on 8-12 weeks for a small site, with discovery alone taking 2-4 weeks. I found no reliable 2026 price for a small Spanish shop redesign; only platform subscription prices were citable.

### Cited Findings
- "Most website redesign projects follow seven phases: discovery, UX design, UI design, development, content migration, quality assurance, and launch." — [Low/Code Agency, phases of a website redesign](https://www.lowcode.agency/blog/phases-of-a-website-redesign)
- Other guides list "six to seven distinct phases", or strategy / design / development / QA / launch. — [Low/Code Agency, redesign process](https://www.lowcode.agency/blog/website-redesign-process); [Presta, 9 phases of a redesign process (2026)](https://wearepresta.com/9-phases-of-a-website-redesign-process-that-actually-ship-in-2026/)
- Timeline estimates: 6-12 weeks for a small marketing website, 10-20 weeks for a custom website, two to six months or longer for complex e-commerce and enterprise projects. — [Clay, how long does a website redesign take](https://clay.global/blog/top-web-design-agencies/how-long-to-design-a-website)
- 8-12 weeks for a 5-10 page small-business redesign, of which discovery is 2-4 weeks (a second guide from the same agency says 2-3 weeks). — [Low/Code Agency, redesign timeline](https://www.lowcode.agency/blog/website-redesign-timeline)
- Cost is hard to predict; it depends mainly on platform, number of pages and integrations, and whether the work is visual only or includes functionality. — [HubSpot, ecommerce website redesign](https://blog.hubspot.com/website/ecommerce-website-redesign) (attribution by best match among the search results; the summary did not name the page)
- Platform cost reference, Spain: Shopify Basic from 32 EUR/month, or 24 EUR/month billed annually, as read on 12 Sept 2026, excluding apps, domain, services and taxes. — [m8d, Shopify precios](https://m8d.io/shopify-precios/); a second Spanish source gives 36 EUR/month for Basic — [Impulsa eCommerce](https://impulsaecommerce.com/shopify-precios/). The two disagree; confirm on [shopify.com/es-es/precios](https://shopify.com/es-es/precios).
- Shopify-directory agencies generally show "Contact for pricing" and do not publish rates. — [Shopify partner directory example](https://www.shopify.com/partners/directory/partner/migraciones-io)
- Google's design team warns of a specific phase-order risk with AI: designers "risk getting trapped by 'vibe coding' a highly polished, interactive prototype before the fundamental questions are actually solved". — [Google Design, Code is a Design Material](https://design.google/library/code-is-a-design-material)
- Google's own advice on sequencing a revamp: "Plan your changes to your site one after the other, not everything at the same time", and time a move for a low-traffic period if possible. — [Google Search Central, site move with URL changes](https://developers.google.com/search/docs/crawling-indexing/site-move-with-url-changes)

### Inferences
- A workable phase list for this project, merging the agency phases with the brief's list: (1) discovery and audit of the current site (URL inventory, traffic and sales baseline, access inventory); (2) brand and art direction (moodboard, references, typography, photography direction); (3) information architecture (sitemap, navigation, URL scheme, which old URLs map where); (4) design system (tokens, components); (5) clickable prototype; (6) build; (7) content and photography; (8) QA (functional, payments, accessibility, SEO, performance); (9) launch (DNS cutover); (10) post-launch monitoring and decommissioning of WordPress.
- Agency durations assume a team. With one technical person and AI agents the build phase compresses, but the phases that depend on people other than the developer do not: brand decisions, photography, copy, legal texts, obtaining credentials from the previous provider, the bank's payment-gateway activation. Those are the realistic critical path. This is my inference, not a sourced figure.
- For a fashion brand in Spain, avoid launching in the weeks before peak sales (Black Friday, Christmas, rebajas), following Google's low-traffic timing advice.

### Gaps
- No citable 2026 price range for a small e-commerce redesign in Spain (agency or freelance), nor a phase-by-phase cost split. The searches returned only "contact for pricing" pages and freelancer listings without visible prices. Three quotes from Spanish agencies would be the way to establish it.
- No sourced duration for a solo-developer-plus-AI build; all cited durations are agency timelines.

## 2. AI-assisted workflow in 2026: from moodboard to design system to code

### Takeaway
Two routes are documented: code-first (prototype directly in the real stack with an agent, verify by screenshot) and Figma-first (design in Figma, implement through the Figma MCP server, with a Claude-Code-only tool to send running UI back into Figma). The documented failure mode is convergence on a generic "AI slop" look, and the documented remedy is to write the design system as explicit tokens and banned defaults before any code, then iterate with Playwright screenshots against references.

### Cited Findings
**Figma MCP route**
- Setup: Figma recommends installing its Claude Code plugin (bundles the MCP settings and Agent Skills); the manual route is `claude mcp add --transport http figma https://mcp.figma.com/mcp`, then authenticate via `/mcp`. A desktop (local) server option also exists. — [Figma MCP server guide (GitHub)](https://github.com/figma/mcp-server-guide); [Figma help](https://help.figma.com/hc/en-us/articles/32132100833559)
- What the agent can read: components, variables, layout data, FigJam content and Make resources. Figma calls Code Connect mappings "the most powerful way to guide the MCP workflow". — [Figma MCP server guide](https://github.com/figma/mcp-server-guide)
- Basic flow: select a frame in Figma, copy its URL, paste it into the coding agent and ask it to implement; the current selection can also be the source. — [Figma, MCP use cases](https://www.figma.com/resource-library/figma-mcp-use-cases/)
- Reverse direction: the `generate_figma_design` tool sends a running Claude Code interface back to Figma as editable layers; per Builder.io it is Claude-Code-only and remote-MCP-only. — [Builder.io, Claude Code to Figma](https://www.builder.io/blog/claude-code-to-figma)
- Caveat: the roundtrip adds friction at each handoff between tools. — [Builder.io, Claude Code + Figma MCP server](https://www.builder.io/blog/claude-code-figma-mcp-server) (vendor with a competing product; treat as opinion)

**Code-first route**
- The field is split: a March 2026 Figma forum thread describes designers either keeping the full Figma workflow and handing off to AI for code, or skipping Figma entirely. — [Figma forum](https://forum.figma.com/chat-and-connect-27/what-happens-to-the-design-process-when-ai-generates-the-frontend-52466)
- A 2026 survey reports 38.4% of respondents using Claude Code weekly and 34.8% using Figma Make. — [UX Collective, The design vibeshift](https://uxdesign.cc/the-design-vibeshift-894001f64fa8) (attribution by best match; member-only article, survey methodology not seen)
- Hybrid practice at Plotly: start with an idea in Figma or a sketch, then prompt an AI model in the code editor to prototype the experience. — [Plotly blog](https://plotly.com/blog/plotly-designers-build-beyond-figma-mockups-ai/)
- A code prototype gives "a functional prototype of your real interface, running with real behavior, without the backend behind it". — [Eleken, Figma prototype vs code prototype](https://www.eleken.co/blog-posts/figma-prototype-vs-code-prototype) (attribution by best match)
- Named risks of code-first: premature polish before the fundamental questions are settled — [Google Design](https://design.google/library/code-is-a-design-material); drift between what was approved and what gets built, and nobody keeping the big-picture view when everyone ships straight to code — [Figma forum thread](https://forum.figma.com/chat-and-connect-27/what-happens-to-the-design-process-when-ai-generates-the-frontend-52466) (attribution by best match).

**The generic "AI look" and how to avoid it**
- Anthropic's own article: models "converge toward 'on distribution' outputs", which users call the "AI slop" aesthetic; the fix is to name explicitly the defaults to avoid and the alternatives to prefer, packaged as a Skill. It also recommends backgrounds that "create atmosphere and depth" over flat solid colours. — [Anthropic, Improving frontend design through Skills](https://claude.com/blog/improving-frontend-design-through-skills)
- The frontend-design skill steers away from overused fonts (Arial, Inter, Roboto, system fonts) and suggests pairing a distinctive display font with a refined body font. — [frontend-design skill reference](https://www.mintlify.com/anthropics/skills/reference/frontend-design)
- Community guidance: never use the default Tailwind palette or raw hex values in JSX; define custom named design tokens in the Tailwind config. — [UX Planet, 5 tips to prevent generic web design in Claude Code](https://uxplanet.org/5-tips-to-prevent-generic-web-design-in-claude-code-7cc044760453) (attribution by best match; member-only)
- Design system before code: a community skill (ConardLi/web-design-skill) has the agent declare design tokens in markdown before writing code, ordering the work as requirements, then existing design context (code preferred over screenshots), then design system. — [Walkthrough of web-design-skill, April 2026](https://recca0120.github.io/en/2026/04/25/web-design-skill-claude-design/)
- Visual verification loop: the agent opens the app in a real headless browser with Playwright, screenshots every page, and compares the implementation against reference screenshots across multiple viewports. — [UX Planet, Claude Code sucks at UI design: fix in two steps](https://uxplanet.org/claude-code-sucks-at-ui-design-6c83450e0090) (attribution by best match)
- Installation: the skill goes in the project's `.claude/skills/` folder or is installed as a plugin, with a CLAUDE.md instruction requiring it for every frontend task. — [Medium, the anti AI-slop UI design skill](https://medium.com/@porter.nicholas/anthropic-skills-marketplace-the-anti-ai-slop-ui-design-skill-a572d0cfef4f) (attribution by best match)

**Accessibility as a legal requirement, not a nicety**
- Spain's Ley 11/2023 transposes the European Accessibility Act and makes e-commerce services subject to accessibility requirements from 28 June 2025; the technical standard pointed to is EN 301 549. — [Level Access, Spanish accessibility requirements](https://www.levelaccess.com/blog/spanish-accessibility-requirements/); [CMS Law on the Spanish transposition](https://cms.law/en/esp/publication/la-trasposicion-de-la-directiva-ue-2019-882-relativa-a-los-requisitos-minimos-de-accesibilidad-de-determinados-productos-y-servicios)
- Microenterprises providing services are exempt from the EAA requirements. — [CCPC Ireland, EAA guidelines for microenterprises](https://www.ccpc.ie/business/enforcement/accessibility/european-accessibility-act-guidelines-for-microenterprises/). The exemption does not extend to products, and one law firm advises building to the requirements anyway unless the business never plans to grow. — [Taylor Wessing, key EAA exemptions](https://www.taylorwessing.com/en/interface/2025/accessibility/key-eu-accessibility-act-exemptions-and-the-challenges-they-pose)
- Penalty ceilings quoted for Spain conflict: up to 600,000 EUR for very serious infringements in several sources, up to 1,000,000 EUR in another. — [Legalitas](https://www.legalitas.com/actualidad/european-accessibility-act); [scandiweb](https://scandiweb.com/blog/european-accessibility-act/) (which source gave which figure was not identified by the search summary; verify against BOE-A-2023-11022)

### Inferences
- Recommended route for one technical person with a small catalogue: code-first. Build a local clickable prototype in the target stack with real product data and real photos, review it in the browser, and add Figma only if an outside designer joins or the owner wants to move pixels by hand (the `generate_figma_design` return path covers that case). Reason: with one person there is no designer-developer handoff for Figma to mediate, and each tool hop costs time. This is my judgement from the cited trade-offs, not a sourced recommendation.
- Inputs the agent needs before the first screen, assembled from the cited "context before code" guidance plus practice: brand guidelines or at least a written brand description (tone, price position, audience); logo in vector format (SVG) and its variants; licensed font files or chosen web fonts; a colour palette with roles; product photos at full resolution with a consistent naming scheme; the product data export (see section 4); real copy for home, about, shipping/returns and legal pages; 3-6 reference sites with a note per site on what exactly is liked (see section 3 for the limits); the target sitemap and URL scheme; the list of languages and markets.
- A concrete loop: (a) write `DESIGN.md` with tokens (colour roles, type scale, spacing, radii, motion) and a list of banned defaults; (b) build a single page that renders every component (a "kitchen sink") and iterate on that until it looks like the brand; (c) build the five page types: home, collection, product, cart/checkout, content page; (d) Playwright screenshots at mobile and desktop widths after each change, read by the agent and by a human; (e) only then wire commerce. The project's own CLAUDE.md already documents driving Playwright with the installed Chrome, so the tooling habit exists.
- Inconsistent components come from letting the agent restyle per page. Mitigation: components consume tokens only, no one-off values, and a lint or grep check for raw hex colours.
- Whether the brand is legally a microenterprise (fewer than 10 staff and at most 2M EUR turnover is the EU definition as I recall it; unverified here) and whether an online shop counts as an exempt "service" should not be assumed; building to WCAG AA from the start is cheap in a new build and expensive to retrofit.

### Gaps
- No source found on accessibility defects specific to AI-generated front ends (semantic markup, keyboard navigation, contrast); the code-first literature the search returned does not discuss it.
- I found no explicit statement in the results that WCAG 2.1 AA is the required level in Spain; the results name EN 301 549 only.
- Several workflow sources are member-only Medium posts, vendor blogs or skill registries; apart from Anthropic's and Figma's own pages they are opinion. Exact Figma MCP commands should be rechecked against Figma's current guide, since no dated late-2026 coverage surfaced.
- Whether Spain applies the microenterprise exemption to a small online shop: unresolved, sources disagree on how e-commerce is classified.

## 3. Legal and ethical limits of taking inspiration from competitor sites (EU/Spain)

### Takeaway
Under Spanish unfair-competition law imitation is free by default: layout patterns and UX conventions can be followed. It becomes unlawful when the thing copied is covered by an exclusive right (copyright, trade mark, registered design) or when the imitation causes confusion or takes undue advantage of another's reputation or effort. Photos, copy, logos, brand names and source code fall under exclusive rights and must not be reused.

### Cited Findings
- Art. 11 of Ley 3/1991 de Competencia Desleal sets the general rule that imitation of another's business or professional offerings and initiatives is free, with two exceptions: where they are protected by a legally recognised exclusive right, or where the imitation is unfair. So described by the Tribunal Supremo (STS 5212/2014) as quoted in commentary. — [Economist & Jurist, los actos de imitación en la LCD](https://www.economistjurist.es/articulos-juridicos-destacados/los-actos-de-imitacion-en-la-ley-de-competencia-desleal-2) (attribution by best match); official consolidated text at [BOE, Ley 3/1991](https://www.boe.es/eli/es/l/1991/01/10/3)
- Imitation becomes unfair when it is apt to create an association in consumers' minds regarding the offering, or involves undue exploitation of another's reputation or effort. — [academic paper via CORE](https://core.ac.uk/download/289994428.pdf)
- "The exploitation of another's effort inherent in all imitation is, as a general rule, lawful." — [academic paper via CORE](https://core.ac.uk/download/289986506.pdf)
- Imitation of form or presentation (signs, get-up) is analysed under art. 6 (acts of confusion), not art. 11, which covers the offering itself ("creación material"). — [TFG, Universidad Miguel Hernández](https://dspace.umh.es/bitstream/11000/33249/1/TFG.%20COMPETENCIA%20DESLEAL%20EN%20EL%20DERECHO%20ESPA%c3%91OL.%20Adri%c3%a1n%20Nieto%20Bretones..pdf) (attribution by best match)
- Art. 11.3 covers systematic imitation of a competitor; the regime was adjusted by Ley 29/2009. — [Universidad de Jaén repository](https://creapre.ujaen.es/bitstreams/088485f3-64e5-409a-9976-b012c3bde029/download)
- Art. 12 of the same law deals with exploitation of another's reputation. — [WIPO Lex entry for Ley 3/1991](https://www.wipo.int/wipolex/es/legislation/details/1325) (mentioned only in passing; text not retrieved)
- Spanish courts have applied art. 11.2 to copying of website content (the "Wonderful" case, where a first-instance court declared unfair imitation). — [Almacén de Derecho, Aurea Suñol](https://almacendederecho.org/?p=37367) (attribution by best match; the final outcome on appeal was not visible)
- Comparative (Peruvian) scholarship distinguishes bespoke web designs from generic templates when asking what is original enough for copyright, and proposes protecting a site's visual appeal through copyright plus unfair-competition law. — [Foro Jurídico, PUCP](https://revistas.pucp.edu.pe/index.php/forojuridico/article/download/19840/19883) (not Spanish law)
- Spanish scholarship on design protection notes that designers turn to registered design rights as the firmer protection, alongside copyright and art. 11 LCD. — [Cuadernos de Derecho Transnacional, UC3M](https://e-revistas.uc3m.es/index.php/CDT/article/download/5640/4031) (attribution by best match)

### Inferences
- Safe to take: the general structure of a fashion shop (hero image, collection grid, product page with gallery left and buy box right, sticky add-to-cart, size guide drawer), navigation conventions, checkout step order, the idea of an editorial lookbook. These are functional conventions and common to the sector, which is exactly what the "imitation is free" rule protects.
- Not safe to take: any photograph, video or illustration; product descriptions, slogans or other copy; logos, brand names or names of collections (trade marks); HTML/CSS/JS lifted from the site (code is a copyright work; scraping and pasting a competitor's stylesheet is copying); and the overall combination of distinctive elements (palette + typography + photo style + layout + wording) to the point where a customer could think the two brands are connected, which is the confusion and reputation route under arts. 6, 11.2 and 12.
- Practical rule for briefing an AI agent: describe what is liked in words ("generous whitespace, serif display type, full-bleed product photography, two-column product page") and give several references from different brands, never one site with "make it like this". Do not feed a competitor's assets or CSS as source material. Keep the moodboard and the written rationale as evidence of independent creation.
- Fonts need their own licences: a typeface seen on a reference site is licensed to that site, not to an imitator.
- An agent asked to "clone this site" will reproduce protected expression; the legal risk is created by the prompt, so the instruction itself is the control point.

### Gaps
- No Spanish or EU judgment specifically on copying a website's "look and feel" was retrieved, and the literal text of arts. 6, 11 and 12 LCD was not fetched (BOE not opened). The Ley de Propiedad Intelectual provisions on originality, software and databases were not researched at source.
- "Trade dress" is a US concept; I found no source stating how Spanish courts label the equivalent for websites. This section is a legal orientation, not advice; a real dispute needs a Spanish IP lawyer.

## 4. Getting the data out of WordPress/WooCommerce

### Takeaway
WooCommerce's built-in tool exports products only; customers, orders and coupons need the REST API, an extension, or a migration service (Matrixify, LitExtension, Shopify's own importer). Customer passwords do not migrate to Shopify: accounts arrive inactive and customers must be invited to activate them. Moving customer data to a new platform requires a processor contract with the new provider and a check of its international transfers.

### Cited Findings
**Export paths**
- The core Product CSV Importer and Exporter handles products and is reached from Products > All Products (Import and Export buttons); it supports only CSV and cannot assign a specific ID to a new product on import. — [WooCommerce docs, Product CSV Importer and Exporter](https://woocommerce.com/document/product-csv-importer-exporter/)
- The core exporter can be extended with custom columns through filters such as `woocommerce_product_export_column_names`. — [WooCommerce wiki on GitHub](https://github.com/woocommerce/woocommerce/wiki/Product-CSV-Importer-&-Exporter)
- Customers, orders and coupons: the official paid extension "WooCommerce Customer / Order / Coupon Export" exports them to CSV or XML from the admin. — [WooCommerce docs](https://woocommerce.com/document/ordercustomer-csv-export/)
- The WooCommerce REST API covers orders, customers, products and coupons; create a read-only key under WooCommerce > Settings > Advanced > REST API. — [Airbyte, WooCommerce overview](https://airbyte.com/learn/woocommerce)
- Third-party plugins cover orders, customers, reviews, subscriptions and coupons in paid tiers. — [PlusCodes plugin page on wordpress.org](https://ja.wordpress.org/plugins/pluscodes-product-csv-import-export-for-woocommerce/)

**Migration services (Shopify as the example target)**
- LitExtension's Shopify app installs free and bills by number of entities migrated (USD); the free demo is capped at 20 products, 20 orders and 20 customers; the price comes from an online calculator. — [LitExtension on the Shopify App Store](https://apps.shopify.com/litextension-shopify-migration-app); [LitExtension pricing](https://litextension.com/pricing?target=shopify)
- LitExtension lists customer-password migration, SEO URL migration and 301 redirects as paid additional options. — [LitExtension pricing](https://litextension.com/pricing?target=shopify)
- LitExtension's guide says the demo previews how products, customers, orders and URLs will transfer, and that old WooCommerce URLs can be redirected to the matching Shopify pages. — [LitExtension, migrate from WooCommerce to Shopify](https://litextension.com/blog/migrate-from-woocommerce-to-shopify/)

**Passwords**
- Matrixify: because no platform exports actual passwords, customer accounts are not active after migration; the customers are imported and each is sent an activation invite, which can also be sent later in bulk with the app. — [Matrixify tutorial](https://matrixify.app/tutorials/migrate-customers-new-shopify-store-activate-new-accounts/)
- Shopify hashes and salts passwords, so passwords encrypted elsewhere cannot be imported. — [Shopify Community thread](https://community.shopify.com/t/how-can-i-import-customers-and-their-passwords-to-a-new-platform/191987)
- Built-in bulk account invites are a Shopify Plus feature; other plans need a third-party app or one-by-one invites from each customer's admin page. — [Shopify Community, Bulk Account Invite](https://community.shopify.com/t/bulk-account-invite/192996)
- A merchant who bulk-sent invites worried they would be flagged as spam. — [Shopify Community thread](https://community.shopify.com/t/customer-password-reset-transfering-from-wordpress-woocommerce/400989) (anecdote)
- A third-party tool can generate Shopify activation links for WooCommerce customers. — [Ablestar docs](https://ablestar.helpscoutdocs.com/article/48-generating-shopify-activation-links-for-your-woocommerce-customers)
- Conflict: LitExtension advertises "Customer Password Migration" as an option while Matrixify and the Shopify community say passwords cannot be imported. — [LitExtension pricing](https://litextension.com/pricing?target=shopify); contradicted by [Matrixify](https://matrixify.app/tutorials/migrate-customers-new-shopify-store-activate-new-accounts/). How LitExtension's option works on a Shopify target was not established.

**GDPR**
- Art. 28 GDPR requires a written contract between controller and processor; Shopify incorporates a Data Processing Addendum into its terms of service. — [Shopify España, RGPD en tiendas Shopify](https://es.shopify.com/blog/rgpd-en-tiendas-shopify); [Legiscope on art. 28](https://www.legiscope.com/blog/articulo-28-rgpd-obligaciones.html)
- Shopify's sub-processor page: Shopify Inc. provides the platform to Shopify International Limited; transfers to Canada rely on the Commission's adequacy decision for Canada; Shopify has applied for Binding Corporate Rules for intra-group transfers. — [Shopify, subprocessors](https://help.shopify.com/es/manual/privacy-and-security/privacy/subprocessors)
- EDPB Opinion 22/2024: art. 28 must be complied with together with Chapter V (international transfers), and the art. 28 standard clauses do not by themselves secure Chapter V compliance. — [EDPB Opinion 22/2024 (ES)](https://www.edpb.europa.eu/system/files/2025-05/edpb_opinion_202422_relianceonprocessors-sub-processors_es.pdf)

### Inferences
- With a small catalogue, the cheapest and most controllable route for one technical person is a script against the WooCommerce REST API (`/wp-json/wc/v3/products`, variations, categories, customers, orders, coupons, reviews) with a read-only key, saving raw JSON plus all image files, then transforming to the target's import format. The endpoint names are from my own knowledge; the search confirmed only that the API covers those resources. `wp wc ...` WP-CLI commands and a plain `mysqldump` are fallbacks when there is shell or database access.
- Take the raw export and a full database + `wp-content/uploads` backup BEFORE any design work starts: it is the agent's product data input, it removes dependency on the old provider, and it is the archive of record for orders (Spanish commercial and tax law requires keeping invoices and accounting records for years; the exact retention periods were not researched here).
- What to migrate versus archive: products, variants, images, categories and redirects must migrate. Customers should migrate only if accounts matter to the brand; for a small shop, guest checkout plus an invitation to re-register may be simpler than a mass activation email. Historic orders can stay in an offline archive and the accounting system instead of being imported. Coupons are usually recreated by hand. Reviews migrate only if the shop has them and the target has a review feature.
- Newsletter consent is separate from account data: export subscriber lists with their consent timestamp from wherever they live (WordPress plugin or email service), and do not treat migrated customers as marketing-opted-in unless the record says so.
- GDPR checklist for the move: sign the new platform's DPA; review its sub-processors and transfer mechanism; update the privacy policy and cookie banner for the new set of providers; record the change in the register of processing activities; minimise (do not carry over dormant accounts with no legal reason to keep them); after decommissioning, get deletion or return of data from the old host and end that processor relationship.
- If the target is not Shopify (a custom build with a commerce backend, or a headless setup), the password problem is the same in kind: WordPress password hashes are in WordPress's own format, so either the new system implements compatible verification and rehashes at first login, or users reset. That is my technical judgement, unsourced.

### Gaps
- Shopify's official WooCommerce migration page and its Store Migration app could not be opened (help.shopify.com not reachable from this session), so I have no first-hand statement of what that app imports. Cart2Cart details were not found at all.
- No per-entity price for LitExtension or Matrixify plan prices were retrieved.
- The WooCommerce `wc/v3` endpoint list and the `wp wc` WP-CLI namespace were not confirmed against current WooCommerce developer docs.
- No AEPD guidance specific to migrating customer data between platforms was found.

## 5. SEO-safe migration

### Takeaway
The redirect map is the step that decides the outcome: every old URL with traffic or backlinks gets a single 301 to its closest equivalent, no chains, nothing dumped on the home page. Google documents no fixed timeline; its guidance says a medium-sized site takes a few weeks for most pages to move in the index, and redirects should stay at least 180 days. Since the domain stays the same here, this is a URL-structure and platform change, not a domain move.

### Cited Findings
**Google documentation and statements**
- "As a general rule, a medium-sized website can take a few weeks for most pages to move in our index; larger sites can take longer." Submitting a sitemap can speed discovery of the new URLs. — [Google Search Central, Cómo trasladar un sitio (ES)](https://developers.google.com/search/docs/crawling-indexing/site-move-with-url-changes?hl=es)
- There are no fixed crawl frequencies; speed depends on site size and possible crawl rate, and a move is complete only once Googlebot has visited every URL on the old and new site at least once. — [Google Search Central, site move with URL changes](https://developers.google.com/search/docs/crawling-indexing/site-move-with-url-changes)
- Use 301 for a permanent move (302 if temporary); "301 and other permanent redirects don't cause a loss in PageRank". Many redirects are fine provided chains do not have too many hops. — [Google Search Central, Redirects and Google Search](https://developers.google.com/search/docs/crawling-indexing/301-redirects)
- Make sure Search Console verification keeps working after the move, and monitor traffic on old and new URLs. — [Google Search Central, site move](https://developers.google.com/search/docs/crawling-indexing/site-move-with-url-changes)
- Maintain redirects "for at least 180 days", longer if they still receive traffic from Google Search. — [Search Console Help, Change of Address tool](https://support.google.com/webmasters/answer/9370220). Note that this figure is stated on the Change of Address page (domain moves); I found no "one year" figure in the retrieved snippets.
- John Mueller: moving a website "almost always results in temporary fluctuations that settle down fairly soon"; there is always some risk. — [Search Engine Roundtable](https://www.seroundtable.com/google-risk-lost-rankings-move-site-25341.html) (attribution by best match)
- Mueller: one-to-one redirected moves are picked up much more quickly, while restructuring or merging content takes longer. — [Search Engine Roundtable](https://seroundtable.com/google-merges-site-splits-moves-25089.html)
- Mueller: expect more fluctuation from the redesign/revamp than from a domain change, and split changes up. — [Search Engine Roundtable](https://seroundtable.com/google-split-web-site-revamp-29827.html) (attribution by best match)
- Some migrations take longer than four months to process. — [Search Engine Journal](https://searchenginejournal.com/google-says-why-site-migrations-can-exceed-4-months/592757)
- A site move does not improve a site's overall quality. — [Search Engine Roundtable](https://seroundtable.com/google-site-move-quality-42545.html)

**Practitioner benchmarks (vendor and agency sources; indicative only)**
- Sites begin to see improvement within 4-12 weeks; larger sites recover more slowly. — likely [Shopify enterprise blog, recover your traffic after web migration](https://www.shopify.com/enterprise/blog/recover-your-traffic-after-web-migration) (the search summary did not name the page)
- A normal temporary dip is roughly 10-30%; a damaging "migration hangover" is 50% or more. — likely [Search Engine Journal, what is a migration hangover](https://www.searchenginejournal.com/what-is-a-migration-hangover-traffic-drop-how-do-you-avoid-it/) (page not named by the summary)
- After a traffic drop, first confirm tracking works, then check redirects: it "almost always starts with redirects". — [Search Engine Journal, Ask an SEO](https://www.searchenginejournal.com/ask-an-seo-how-can-we-recover-drop-in-organic-traffic-from-site-migration/550915) (attribution by best match)
- Case: a site lost nearly 50% of organic traffic year over year after a replatforming plus HTTPS move. — [Search Engine Land (Merkle)](https://searchengineland.com/how-to-spin-a-bad-site-migration-into-higher-traffic-and-conversions-318791). Case: urgent fixes took about 90 days, with authority and content work running months longer. — [IWD Agency, Pryor Learning](https://www.iwdagency.com/blogs/news/seo-migration-recovery-salesforce-commerce-cloud/)

**Checklist items**
- Find all indexed and non-indexed pages before building the redirect map. Map every important old URL to its single most relevant final URL; 301 only; eliminate chains (A to B to C). Blanket redirects to the home page can be treated by Google as soft 404s. Benchmark rankings, traffic and key metrics before launch. — [Backlinko, website migration checklist](https://backlinko.com/website-migration-checklist); [seomator, 24-step checklist (2026)](https://seomator.com/blog/website-migration-checklist-for-seo); [Search Engine Land, ultimate site migration SEO checklist](https://searchengineland.com/guide/ultimate-site-migration-seo-checklist) (the summary did not tie each item to one page)
- Screaming Frog: upload the old URL list in list mode; enable "Always Follow Redirects" (Configuration > Spider > Advanced) so each old URL is followed to its final target; export Reports > Redirects > Redirect Chains, which shows hop count and flags loops. — [Screaming Frog, how to audit redirects](https://www.screamingfrog.co.uk/audit-redirects/); [Builtvisible, mapping 301 redirects](https://builtvisible.com/mapping-301-redirects-for-seo-friendly-site-migrations/)
- Screaming Frog staging-versus-live: switch to database storage mode, then Mode > Compare and select the live crawl and the staging crawl. — [Screaming Frog, how to use list mode](https://www.screamingfrog.co.uk/seo-spider/tutorials/how-to-use-list-mode/) (attribution by best match)

### Inferences
- Step-by-step for this project:
  1. Inventory (before any build): crawl www.puntotres.es with Screaming Frog (the free version's 500-URL cap, as I recall it, may be enough for a small catalogue; unverified); export Search Console > Performance > Pages for the maximum 16 months, plus the Links report (top linked pages); export GA4 landing pages with revenue; pull the WordPress XML sitemaps. Union them into one sheet with clicks, revenue and backlinks per URL.
  2. Record for each URL: title, meta description, H1, canonical, hreflang, structured data present, indexability. This is the "before" to copy from and compare against.
  3. Decide the new URL scheme. WooCommerce defaults are `/producto/<slug>/` or `/product/<slug>/` and `/categoria-producto/<slug>/` (my recollection of WooCommerce/Spanish defaults; check the live site). Shopify forces `/products/<handle>` and `/collections/<handle>`; a custom build can keep the old paths exactly, which removes most of the redirect risk. Keeping URLs is a real argument for the technology choice.
  4. Build the redirect map: one row per old URL to one final URL, 301. Include paginated, tag, attachment and feed URLs, `?p=` IDs if indexed, both `/es/`-style language variants if any, and image URLs under `/wp-content/uploads/` if Google Images brings traffic.
  5. On staging: carry over titles, descriptions, canonical tags, Product/Offer/Breadcrumb/Organization JSON-LD and hreflang; generate a new XML sitemap; keep staging out of the index (password or `noindex`), and make sure that block is removed at launch, the classic launch-day failure.
  6. Test the map before launch: Screaming Frog list mode against staging with the old URLs rewritten to the staging host.
  7. Launch day: submit the new sitemap in Search Console, inspect and request indexing for the top URLs, rerun the list-mode crawl against production.
  8. After launch: check Search Console Pages (not found, redirect errors) and server 404 logs daily for two weeks, then weekly; add redirects for any 404 that has traffic or links.
- The Change of Address tool does not apply, because the domain does not change; verification should be a DNS (Domain property) verification, which survives a platform change, unlike an HTML file or a tag injected by a WordPress plugin.
- Expected outcome to communicate to the owner: some fluctuation for a few weeks is normal even when everything is right; a drop beyond roughly 30% or lasting beyond about three months signals a defect (usually redirects, an accidental noindex, or lost content), not normal settling. This combines Google's statements with vendor benchmarks and is not a guarantee.
- Because Mueller says redesign causes more fluctuation than the move itself, changing design, URL structure, content and platform in one day concentrates risk; keeping URLs and page titles stable at launch and rewriting copy later reduces it.

### Gaps
- Google's site-move page was not opened, so its full step list, its hreflang and robots.txt guidance and any statement about how long to keep redirects on that page are unverified. The "at least one year" figure often repeated by practitioners was not found in the retrieved snippets.
- No dated 2025-2026 replatforming case study with full traffic curves, and none for a small Spanish shop. The recovery ranges come from vendors and agencies with a commercial interest.
- No sourced step-by-step for Search Console exports; the menu paths above are from my own knowledge.
- Impact of AI search surfaces (AI Overviews and similar) on migration was not researched.

## 6. Launch mechanics: staging, DNS cutover, SSL, rollback, monitoring

### Takeaway
Lower the TTL only on the records being switched two to three days ahead, export the whole DNS zone first, leave MX and mail-related TXT records alone, keep the old host running until everything is tested, and remember that rollback speed equals the TTL. Payments are tested in the gateway's test environment and switched to production keys, which for Redsys involves the bank.

### Cited Findings
- Lower the TTL 2-3 days before the change; one guide suggests 300 seconds 48 hours before launch. — [NameSilo, launch-day DNS and safe cutovers](https://www.namesilo.com/blog/en/websites-hosting/launch-day-dns-blue-green-domains-shadow-traffic-and-safe-cutovers)
- Lower the TTL only on the records actually being switched (usually A/AAAA and sometimes www) and leave MX alone unless email is moving; many providers reject a TTL of 0. — [HostPerl, DNS cutover planning for live sites](https://hostperl.com/kb/tutorials/dns-cutover-planning-for-live-sites). The two guides differ on whether to touch MX TTLs; the narrower advice fits a site-only move.
- Before touching anything, export or screenshot every record in the zone: A, AAAA, CNAME, MX, TXT, NS, SRV, SOA. — [DEV Community, the DNS migration checklist nobody talks about](https://dev.to/apiverve/the-dns-migration-checklist-nobody-talks-about-3ij1) (attribution by best match)
- It is easy to update A records for the website while overlooking MX records for email; a site can work while email, verification records or subdomains fail. Copy MX and SPF, DKIM, DMARC and other TXT records if the DNS host changes. — [InMotion Hosting, DNS migration guide](https://www.inmotionhosting.com/blog/complete-dns-migration-guide/)
- Without low TTLs a rollback could take 24 hours to reach customers. Keep the old host running until website, email, forms and scheduled integrations are tested. — [Cohosta, DNS cutover plan: TTL timing and rollback steps](https://cohosta.com/?p=2595) (attribution by best match)
- A rollback path should not depend on the new environment being healthy. — [Gravitee, DNS cutover playbook](https://www.gravitee.io/cutover-playbook.html)
- After switching: check several public resolvers, load the site from a different network, send test emails; some ISPs and corporate resolvers can take longer than 48 hours. — [TekLan Hosting, DNS checklist before launch](https://teklanhosting.co.uk/blog/dns-checklist-before-launch) (attribution by best match)
- Keep the original site reachable on a private address for a few weeks after launch to compare against the new one. — [Programming Insider](https://programminginsider.com/what-to-check-before-you-rebuild-a-business-website-on-wordpress/)
- Redsys: test endpoint `https://sis-t.redsys.es:25443/sis/realizarPago`, production endpoint `https://sis.redsys.es/sis/realizarPago`; the terminal's SHA-256 key differs between test and production. — [Redsys, manual de integración por redirección](https://canales.redsys.es/ayuda/documentacion/Manual%20integracion%20para%20conexion%20por%20Redireccion.pdf)
- Redsys go-live: after the test purchases succeed, the merchant asks the bank to move the virtual POS to the live environment and receives the definitive keys; test card numbers come in the configuration guide sent by the bank. — [BBVA, integrar TPV Redsys](https://www.bbva.es/finanzas-vistazo/ae/tpv/integrar-tpv-redsys-woocommerce-prestashop.html); [Golfmanager help, Redsys](https://intercom.help/golfmanager/es/articles/5429274-redsys)

### Inferences
- Cutover runbook (T = launch moment):
  - T-14 days: staging complete on a non-indexed, password-protected URL (hosted platforms have a storefront password; on Vercel/Netlify/Cloudflare-style hosts use deployment protection or basic auth). Content freeze date announced for the old site.
  - T-7: add the production domain to the new host and pre-issue the TLS certificate where the host supports DNS-based validation, so HTTPS works from the first second. Check for an HSTS header on the old site: if it is set, the new site must serve valid HTTPS immediately.
  - T-3: export the DNS zone; lower TTL on apex A/AAAA and `www` to 300 s. Do not touch MX, SPF, DKIM, DMARC, or verification TXT records.
  - T-1: final product/stock/order sync; full backup of WordPress (files + database); put WooCommerce in catalogue mode or show a maintenance notice so no orders land on the old site during the switch; place end-to-end test orders on the new site with the gateway in test mode.
  - T: switch the gateway to live keys; change A/AAAA (or CNAME for `www`); verify with `dig` against several public resolvers; place one real low-value order per payment method and refund it; check the order confirmation email, the stock decrement and the gateway notification/webhook URL (Redsys notification URL, Stripe webhook endpoint, PayPal return URLs all point at the old platform until changed).
  - T+1 hour to T+14 days: watch 404s, orders per day against baseline, payment failures, Search Console, uptime monitor. Old WordPress stays intact but unreachable publicly (see below) as the rollback target.
  - T+14 or later: raise TTLs back to normal (for example 3600 s); proceed to decommissioning.
- Rollback criteria should be written down in advance (for example: checkout broken for more than 30 minutes, or payments failing). Rollback is: point the A record back to the old host, reopen the old checkout. Orders placed on the new site in the meantime must be handled manually, which is why the old site's data should not be modified during the window.
- Keep the old WordPress reachable only by its server IP/hosts-file entry or a temporary hostname protected with HTTP authentication and `noindex`, so it can be consulted and used for rollback without being a second public copy of the shop.
- Launch early in the week and early in the day, not on a Friday and not during a campaign.
- Transactional email (order confirmations) usually changes sender platform at launch; SPF/DKIM for the new sender must be added to DNS beforehand or confirmations land in spam. This is separate from keeping MX intact.

### Gaps
- No source specific to password-protecting previews on each candidate host, nor to Stripe/PayPal live-mode switching, was retrieved; those steps are from general knowledge.
- Whether the brand's DNS is hosted at the registrar, at the WordPress host or elsewhere is unknown and changes the runbook: if the web host is also the DNS host, DNS must be moved or kept alive before that hosting is cancelled.

## 7. Access and credentials needed from the current setup

### Takeaway
The client should own every account (domain, registrar, DNS, hosting, email, analytics, billing) with the provider on delegated access; when an agency built the site, in practice the agency often holds them, and domain ownership and website ownership are separate questions governed by different things.

### Cited Findings
- Recommended model: the client owns the domain, registrar, DNS, hosting, email, analytics and billing accounts, and the agency manages them through delegated access, with no shared employee login. — [NameSilo, domain management for agencies](https://www.namesilo.com/blog/en/domain-names/domain-management-for-agencies-best-practices-for-client-ownership-and-access)
- A designer who insists on registering the domain "for simplicity" is a warning sign. — [GTStu, who owns your website: ownership checklist](https://gtstu.com/website-ownership-checklist-before-hiring-a-designer/) (attribution by best match)
- Request all login credentials for the hosting platform, CMS and domain registrar; back up the entire website immediately once access is granted. — [JustAnswer Q&A](https://www.justanswer.com/software/ouky8-hired-digital-agency-design-website-no.html) (low-authority source)
- Handover checklists include DNS management (where it lives, how to access it, documented) and design files such as logos, graphics and mockups. — [Seahawk Media, website handover checklist](https://seahawkmedia.com/guides/smb/website-handover-checklist/); [Prateeksha, website ownership handover checklist](https://prateeksha.com/blog/website-ownership-handover-checklist)
- Domain and website are separate: the website is the code, design and content, and its ownership is governed by the contract and copyright law, not by who holds the domain; an explicit copyright assignment clause is the reliable way to secure it. — [GTStu ownership checklist](https://gtstu.com/website-ownership-checklist-before-hiring-a-designer/) (attribution by best match; not Spain-specific)
- Agency-side offboarding checklists exist and can be sent to the provider as the expected standard. — [Rocket.net, agency guide to offboarding client websites](https://rocket.net/blog/agency-guide-to-offboarding-client-websites/); [Viget, website transition checklist](https://www.viget.com/articles/your-website-transition-checklist)

### Inferences
- Access inventory to request, in order of how much each one can block the project:
  1. Domain registrar account for puntotres.es (who is the registered holder, the "titular", at the .es registry: the company or the provider?). Without it there is no launch.
  2. DNS zone: where it is hosted and edit access. Export it on day one.
  3. Hosting control panel (cPanel/Plesk or the host's own), plus SFTP/SSH and database (phpMyAdmin or credentials) for a full backup.
  4. WordPress administrator account (a real admin, not a shop-manager role) to install nothing new but to export data and create a read-only WooCommerce REST key.
  5. Google Search Console (owner level, ideally a Domain property verified by DNS) and Google Analytics 4 (administrator), Google Merchant Center and Google Business Profile if used, Meta Business/Pixel and catalogue if used.
  6. Payment: Redsys merchant code (FUC), terminal number and keys, obtained from the bank, not the agency; Stripe and PayPal accounts in the company's name with the technical person added as a user.
  7. Email: where mailboxes live (same hosting, Google Workspace, Microsoft 365). If mail is on the same hosting plan as WordPress, cancelling that plan kills the mailboxes: decide mail hosting before decommissioning.
  8. Transactional/newsletter email service (Mailchimp, Brevo, SMTP plugin) and its sender-domain DNS records.
  9. Licences paid by the agency (premium theme, plugins), only relevant if they hold data to export.
  10. Shipping, invoicing or ERP connectors, cookie-consent service, review service, any marketplace feeds that read from the shop.
  11. Brand assets: logo source files, fonts and their licences, original full-resolution photography and the usage rights for it.
- Who holds what, typically: the bank holds the Redsys relationship; the company usually holds PayPal/Stripe; the outside provider often holds registrar, hosting, WordPress admin and sometimes Search Console/Analytics created under the agency's own Google account. Where analytics live in the agency's account, ask to be added as owner/admin rather than recreated, to keep history. This is experience-based, not sourced.
- Ask for access before announcing the replacement project to the provider is unnecessary and adversarial; but do ask early, in writing, with a date, because this step depends on a third party and is the most common schedule risk.
- Create individual named accounts and a password manager entry per service; rotate every credential the old provider knew after launch.

### Gaps
- No source on Search Console ownership transfer or on the .es registry's (Red.es / dominios.es) procedure for changing the holder or the registrar; not researched.
- No Spanish-law source on who owns a website's code and design when the contract is silent.
- Which of these services puntotres.es actually uses is unknown.

## 8. Decommissioning WordPress securely

### Takeaway
Treat it as a decommissioning project, not a deletion: cold backup first, redirects living on the new platform (not on the old WordPress), then remove the install, its database and the services around it. An old WordPress left running unpatched is a combined exposure of old core, old PHP and old database.

### Cited Findings
- A decommissioning plan includes setting up redirects so visitors and search engines do not hit errors, decommissioning databases, changing firewall configuration, retiring associated applications, and monitoring analytics for several months afterwards. — [Digital.gov, an introduction to decommissioning sites](https://digital.gov/resources/an-introduction-to-decommissioning-sites)
- Export a cold backup for retention before deleting. Also cancel the services around the site: offsite backup subscriptions, malware scanning, uptime monitors pointed at the old URL, CDN accounts. — [Superblog, how to leave WordPress: exit checklist (2026)](https://superblog.ai/blog/exit-wordpress/)
- Deleting the old site ends any redirects it was serving, so redirects must not depend on it. — [WordPress.org support thread](https://wordpress.org/support/?p=16703789) (attribution by best match)
- Legacy installs accumulate unpatched risk: old WordPress version, old PHP and old database together, with no security patches; WordPress dropped security support for legacy versions in July 2025. — [SiteCare](https://sitecare.com/wordpress-drops-security-support-for-legacy-versions/)
- Unused WordPress sites kept on a hosting account are a risk to the other sites on it. — [GreenGeeks, dangers of keeping unused WordPress sites](https://www.greengeeks.com/blog/dangers-keeping-unused-wordpress-sites/)
- Plugins leave remnants (option rows, files) after removal. — [DEV Community, the WordPress plugin graveyard](https://dev.to/davidshusterman/the-wordpress-plugin-graveyard-how-to-clean-up-legacy-sites-10ep)
- An old WordPress can be archived as a static copy instead of being kept as a running application. — [Viktor Petersson, how to archive an old WordPress site](https://vpetersson.com/2014/12/04/how-to-deal-witharchive-an-old-wordpress-site/) (2014; technique still valid, details dated)

### Inferences
- Sequence: (1) final full backup: database dump, `wp-content` (uploads, theme, plugins), `wp-config.php`, plus the structured exports from section 4; store two copies, one offline, encrypted, because it contains customer personal data; verify the backup restores (open the SQL, spot-check images). (2) Keep the install intact but not public for the rollback window. (3) After the window: delete files and drop the database on the host, delete database users, FTP/SFTP accounts and any scheduled tasks; revoke WooCommerce API keys, payment-gateway credentials and webhooks that pointed at WordPress; remove the WordPress-era Search Console verification methods and third-party integrations. (4) Cancel the hosting plan only after confirming email and DNS do not depend on it. (5) Remove or repoint every DNS record that pointed at the old server, including forgotten subdomains (`old.`, `staging.`, `dev.`, `tienda.`); a record left pointing at a released IP or a cancelled service can be taken over by someone else. (6) Record the backup's retention date and delete it when the legal retention reason ends (GDPR storage limitation).
- Do not park the old shop at `old.puntotres.es` "just in case": it becomes a duplicate, indexable, unpatched shop holding customer data with a working login page. If a browsable copy is wanted, make a static HTML snapshot behind authentication, or restore the backup on a local machine when needed.
- Redirects must be served by the new platform or the edge (CDN/host config), never by a redirect plugin on the old WordPress.

### Gaps
- No source found specifically on dangling DNS/subdomain takeover in the context of retiring WordPress; that warning is general security knowledge.
- Retention periods for order and invoice data under Spanish law were not researched.
- The US federal guide is not written for small businesses; it is cited for the structure of a decommissioning plan only.

## 9. Ongoing maintenance of the new site

### Takeaway
The generic checklists cover the routine (updates, backups, speed, broken links, security monitoring, domain and hosting renewals) on a daily-to-annual cadence, but I found nothing sourced on the specifics that matter for a custom modern stack; that part below is inference. How much maintenance exists depends almost entirely on the technology choice: a hosted platform removes most of it, a custom build keeps it with the one technical person.

### Cited Findings
- Routine scope: update software, back up files, check site speed, fix broken links, refresh content, monitor security, review SEO, keep domain and hosting active. — [Bluehost, website maintenance guide 2026](https://www.bluehost.com/blog/website-maintenance/) (attribution by best match)
- Checklists are organised into daily, weekly, monthly, quarterly and annual tasks. — [InMotion Hosting, website maintenance checklist](https://www.inmotionhosting.com/blog/website-maintenance-checklist.md) (attribution by best match)
- Keeping the site's core software and plugins consistently updated is listed as a critical item. — [Arounda, website maintenance checklist](https://arounda.agency/blog/website-maintenance-checklist) (attribution by best match)
- One source considers monthly backups sufficient for small websites without much content. — [Fiverr guide to website maintenance](https://www.fiverr.com/resources/guides/programming-tech/website-maintenance) (attribution by best match; this is about content sites, and I would not apply it to a shop taking orders)
- A single vendor blog claims recovering from a hacked small-business website costs 3,000-12,000 USD, excluding lost revenue; unverified. — [codivox, maintenance checklist 2026](https://codivox.pages.dev/blog/website-maintenance-checklist-small-business-2026) (attribution by best match; treat as unconfirmed)
- Small businesses without an IT team may be better served by a maintenance service. — [Hostinger, website maintenance plan](https://www.hostinger.com/ph/tutorials/?p=70605) (attribution by best match)
- Recurring platform cost if a hosted shop is chosen: Shopify Basic 24-36 EUR/month depending on source and billing, plus apps, domain and taxes. — [m8d](https://m8d.io/shopify-precios/); [Impulsa eCommerce](https://impulsaecommerce.com/shopify-precios/)

### Inferences
- Maintenance by architecture:
  - Hosted commerce platform (Shopify-type): the vendor patches, backs up infrastructure, handles PCI scope and uptime. What remains: app updates and app sprawl, theme changes, a periodic catalogue export as the brand's own backup, admin-account hygiene (2FA, remove ex-staff), renewals, monitoring of orders and 404s. Non-technical staff edit products and pages in the admin.
  - Custom front end on a commerce backend or headless setup: add dependency updates (Dependabot or Renovate pull requests, with the Playwright smoke test as the gate), runtime upgrades, secret rotation, database and media backups with a tested restore, uptime and error monitoring, and security headers (HSTS, Content-Security-Policy, X-Content-Type-Options, Referrer-Policy, frame-ancestors) checked with a scanner such as securityheaders.com or Mozilla Observatory. Tool names here are from my own knowledge; no source was retrieved for them.
- Content editing by non-technical staff is the requirement that most constrains a custom build: either the commerce backend's own admin, a headless CMS (hosted ones such as Sanity, Storyblok, Contentful, Prismic, DatoCMS; self-hosted ones such as Strapi, Directus, Payload), or a Git-based CMS for a mostly static site. Each self-hosted piece is another thing to patch. Product names are from my knowledge; pricing and suitability were not researched here and belong to the technology-comparison notes.
- Minimum monitoring for a small shop: an external uptime check on home, a product page and the checkout entry; an alert when no orders arrive for an unusually long time; weekly look at Search Console; payment-gateway failure emails going to a mailbox someone reads.
- Bus factor: with one technical person, write a short runbook (where things are hosted, how to deploy, how to roll back, where the credentials are) and make sure a second person can reach the registrar, the host and the payment accounts. The AI agent makes the code maintainable by others only if the repository documents itself.
- Budget lines to list for the owner even without figures: platform or hosting, domain, email, apps/plugins, CMS seat, monitoring, payment commissions, AI-agent subscription/usage, and the technical person's hours per month.

### Gaps
- No sourced comparison of CMS options for non-technical editors, no 2026 pricing for headless CMSs or hosting, and no sourced maintenance-hours estimate for a small custom shop. The search for Dependabot/Renovate, security headers and headless CMS editing returned only generic small-business checklists.
- Annual cost of ownership for each candidate technology is not established here.
- PCI DSS obligations for a merchant using redirect or hosted-field payments (which self-assessment questionnaire applies) were not researched.
