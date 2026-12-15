# Reference handbag / leather-goods e-commerce sites and requirements for a small Spanish brand's online store (state: December 2026)

> **Method note for the report writer (read first).** In this session only web *search* worked. Direct page fetches were blocked by the session's network allowlist: every brand site (loewe.com, polene-paris.com, hermes.com, etc.), baymard.com and dsca.gob.es were refused. Consequences:
> - I could **not open any brand site or inspect page source**, so platform identification and the pattern-by-pattern site catalogue are only sourced where a search result stated them. Everything else is flagged as unverified in "Inferences"/"Gaps".
> - Baymard figures come from search-result summaries of Baymard's own pages (URLs given), not from reading the full articles. Several figures differ between Baymard pages of different dates; I note that where seen.
> - Legal items are sourced from search summaries of official pages (BOE, AEPD, Ministry of Consumer Affairs / CEC, EUR-Lex, Commission) and law-firm explainers; the BOE consolidated texts were not opened.

---

## 1. Which handbag / leather-goods sites are best-in-class, what platform do they run on, and which patterns stand out?

### Takeaway
Only a few platform facts could be confirmed from sources: Polène and Mansur Gavriel run on Shopify Plus (agency statements), as do Rebecca Minkoff, Hammitt, LeSportsac and MZ Wallace (Shopify case studies); Loewe's site was redesigned by Work & Co and, earlier, AKQA, but the platform is not named. The best-documented pattern set is Polène's: origin ("made by leather goods artisans in Ubrique, Spain") repeated in product-page spec bullets and linked to dedicated manufacturing / materials / artisan stories — the most directly relevant model for a manufacturer launching its own brand.

### Cited Findings

**Platforms confirmed by a source**
- Polène: the agency Spring/Summer states it built the Polène website on Shopify Plus (strategy, design and development; e-commerce launch 2023). This is the agency's own portfolio claim on a staging domain, not a Polène statement. — [Spring/Summer portfolio](https://staging--springsummer.netlify.app/polene)
- Polène's public URLs follow Shopify's standard structure (`/products/<handle>`, `/blogs/<blog>/<article>`, `/pages/<page>`) and it runs separate country subdomains (eng., uk., es., it., nl., au., ca.). — [nl.polene-paris.com product](https://nl.polene-paris.com/products/beri-onda-ecru), [es.polene-paris.com manufacturing](https://es.polene-paris.com/blogs/bags/manufacturing), [au.polene-paris.com about](https://au.polene-paris.com/pages/about-the-brand)
- Mansur Gavriel: Shopify Plus, maintained by agency Sweden Unlimited. The recent full rebuild targeted "slow speed, a buggy monogramming feature, ADA Compliance as well as UX and Design improvements"; scope includes Global-E (cross-border), a custom monogramming app and checkout extensibility. — [Sweden Unlimited case](https://swedenunlimited.com/products/mansur-gavriel)
- Rebecca Minkoff (handbags): Shopify Plus; added 3D models and AR to more than 50 product pages. — [Shopify case study](https://www.shopify.com/es-eu/case-studies/rebecca-minkoff)
- Hammitt (luxury handbags): Shopify Plus site overhaul with partner CDA; Shopify reports +177% traffic, +16% AOV, +233% YoY revenue (vendor-reported). — [Shopify](https://www.shopify.com/ie/enterprise/blog/hammitt-patience-and-partner)
- LeSportsac: moved to Shopify Plus; +20% AOV, +7% conversion (vendor-reported). — [Shopify](https://www.shopify.com/pk/case-studies/lesportsac)
- MZ Wallace (bags): migrated from Salesforce Commerce Cloud to Shopify Plus in four months; 64% lower total cost of ownership (vendor-reported). — [Shopify](https://www.shopify.com/case-studies/mz-wallace)
- Karl Lagerfeld started moving off Salesforce Commerce Cloud to Shopify in January 2025 (vendor-reported) — evidence of the direction of travel among fashion brands, not of any brand in the brief. — [Shopify](https://www.shopify.com/ca-fr/case-studies/karl-lagerfeld)
- Spanish fashion brands with published Shopify case studies (comparables, not handbag makers): Scalpers, Brownie, Flabelus, Bobo Choses, Blue Banana, Etnia Barcelona. — [Scalpers](https://www.shopify.com/co/case-studies/scalpers), [Flabelus](https://www.shopify.com/co/case-studies/flabelus), [Bobo Choses](https://www.shopify.com/es-ca/case-studies/bobo-choses)
- Spanish fashion brands with published Salesforce Commerce Cloud stories: Desigual, Adolfo Domínguez, Pepe Jeans. — [Desigual](https://salesforce.com/uk/customer-success-stories/desigual), [Adolfo Domínguez](https://www.salesforce.com/es/customer-stories/adolfo-dominguez/)
- Loewe: the site was redesigned by Work & Co (Accenture Song) together with Loewe's creative and e-commerce teams in Madrid and Paris; an earlier AKQA "Casa Loewe" platform was deployed in 4 languages and 20+ markets. Neither source names the commerce platform. — [Work & Co](https://work.co/news/inside-the-redesigned-loewe-site/), [AKQA](https://akqa.com/work/loewe/casa-loewe)
- Salesforce B2C Commerce Cloud is being rebranded "Agentforce Commerce" (secondary source). — [jitendrazaa.com](https://www.jitendrazaa.com/blog/salesforce/salesforce-b2c-commerce-cloud-complete-guide/)

**Polène — patterns (from its own pages as surfaced by search)**
- Product pages carry concise spec bullets, including "made by leather goods artisans in Ubrique, Spain", hardware and leather description, and that the bag is delivered in a branded dustbag and cardboard box. — [Polène product page](https://au.polene-paris.com/products/yke-noir-graine)
- Origin on the product page links to a broader editorial section: "Manufacturing" (designers, model makers and leather craftsmen working from a pattern; the small wooden hammer used in Ubrique), "Materials" (why chrome tanning; Gütermann threads), and "The Artisans of Ubrique / Hors-Champ" (photo story focused on the artisans' hands). — [Manufacturing](https://eng.polene-paris.com/blogs/bags/manufacturing), [Materials](https://eng.polene-paris.com/blogs/bags/materials), [Artisans of Ubrique](https://eng.polene-paris.com/blogs/bags/hors-champ)
- Wishlist ("product added to favourites") is present site-wide; pricing changes are communicated on a public "New pricing" news post. — [es.polene-paris.com](https://es.polene-paris.com/blogs/bags/manufacturing), [Polène news](https://au.polene-paris.com/blogs/news/informations)
- Polène's artisan headcount differs across its own pages (1,300 / 2,000 / more than 2,200), probably by date of page. — [Polène about](https://au.polene-paris.com/pages/about-the-brand), [PurseBlog](https://www.purseblog.com/polene/discover-the-creativity-and-craft-behind-polene-paris)
- L Catterton took a minority stake in Polène (context for its scale). — [Monocle](https://monocle.com/fashion/polene-affordable-luxury/)

**Spanish / artisan brands**
- Hereu: founded 2014 by José Bartolomé and Albert Escribano; bags and shoes handmade in Spain by artisans with Spanish and Italian materials; sold through SSENSE, 10 Corso Como, Fashion Clinic (a Palma bag listed at EUR 865 full price on SSENSE). — [Fashion Clinic](https://fashionclinic.com/es/collections/hereu), [SSENSE](https://www.ssense.com/en-pt/women/designers/hereu)
- Malababa: accessories ethically made in Spain, partly with leather recovered from the food industry; has a "Journal" with a "We are sustainable" page; a braided bag cited at EUR 890. — [Malababa journal](https://www.malababa.com/en/journal/we-are-sustainable), [The Industry Fashion](https://www.theindustry.fashion/?p=145316), [Marie Claire](https://www.marie-claire.es/?p=650477)
- Lautem: bags made in Ubrique, with sculptural pieces from Galicia and brass parts from Madrid (lifestyle-press description). — [Divinity](https://divinity.es/blogs/delapestanaaltacon/marcas-bolsos-espanoles-petan-conocer_6_2482290006.html)

**Galleries / roundups**
- HubSpot's luxury-site list includes Bottega Veneta (alongside Gucci, Louis Vuitton, YSL), praising restraint, white space and one large central image; Awwwards keeps a "luxury" category; Shopify publishes a "best online fashion sites" list. None analyses handbag product pages specifically. — [HubSpot](https://blog.hubspot.com/website/luxury-websites), [Awwwards luxury](https://www.awwwards.com/websites/luxury/), [Shopify](https://www.shopify.com/au/enterprise/blog/best-online-fashion-sites)

### Inferences
- For a small manufacturer-owned brand, the closest structural model is Polène (Shopify Plus, product-page origin bullet -> manufacturing/materials/artisan stories, wishlist, country subdomains), not the luxury houses, whose sites are agency-built on enterprise stacks.
- The confirmed evidence points to Shopify (Plus) as the default for contemporary/DTC handbag brands, with migrations away from Salesforce Commerce Cloud (MZ Wallace, Karl Lagerfeld). These are Shopify-published cases, so there is selection bias.
- Mansur Gavriel's rebuild list (speed, monogramming, accessibility, Global-E) is a realistic indication of what goes wrong on a DTC bag site and what to budget for.
- **Unverified researcher recollection (NOT sourced in this session; check with BuiltWith/Wappalyzer or page source before publishing):** Loewe, Bottega Veneta and Bimba y Lola on Salesforce Commerce Cloud; Hermès and Celine on custom/enterprise stacks; A.P.C., AMI Paris, Strathberry, DeMellier, Cuyana, Senreve and Staud on Shopify (Plus); Aspinal of London on Magento/Adobe Commerce; small Spanish brands (Hereu, Lautem, Mint&Rose) typically on Shopify, with some on PrestaShop/WooCommerce.
- **Unverified pattern recollections (same caveat):** Loewe — editorial home hero and a "Craft" section, personalisation and leather-care/repair content; Hermès — playful illustration, strong store locator and "by appointment" flows; Bottega Veneta — very large imagery, minimal chrome; Strathberry and Aspinal — monogramming on the product page; Cuyana — "fewer, better" sustainability and lifetime-care content; Senreve — feature-led pages (what fits inside); DeMellier — per-bag charity ("A Bag, A Life") and made-in-Spain/Italy sourcing page; Bimba y Lola — campaign-led home with dense grids.

### Gaps
- Platform for every brand in the brief except Polène and Mansur Gavriel: not confirmed (brand sites and BuiltWith-type tools unreachable; searches returned nothing). `puntotres.com` itself could not be inspected either.
- Per-site observation of home hero, navigation, listing grid, product-page layout, selectors, video, care guides, reviews and traceability pages: **not done** — sites were unreachable. A follow-up with the hosts allowed (or screenshots by the user) is needed for a real pattern catalogue.
- No source found for Mint&Rose, Pielnoble-type makers or Ubrique workshop sites.
- No independent (non-vendor) conversion data per brand site exists in what I found; "best for conversion" cannot be evidenced, only "well regarded".

---

## 2. What do Baymard and NN/g say are the highest-impact practices (product page, product lists, mobile navigation, checkout)?

### Takeaway
Baymard's benchmarks show most sites are still mediocre where it matters: product pages (only 48% of leading desktop sites "decent" or "good"), mobile product lists (78% "mediocre" or worse) and checkout (about 70% cart abandonment, with extra costs the top avoidable cause and up to 35% conversion gain available from checkout design alone). For accessories specifically: show the product in scale and on a human model, expose all image types as thumbnails, summarise reviews, and keep sizing/dimension information next to the selector.

### Cited Findings

**Product page**
- Only 48% of leading US and European desktop e-commerce sites have a "decent" or "good" product-page UX; none is "perfect" (article "Product Page UX 2026", updated 18 March 2026). — [Baymard](https://baymard.com/blog/current-state-ecommerce-product-page-ux)
- 52% of desktop, 62% of mobile and 64% of app e-commerce sites have "mediocre or worse" product-page UX. — [Baymard](https://baymard.com/research-articles/current-state-ecommerce-product-page-ux)
- 42% of users try to judge a product's size from its images; 28% of sites provide no "in scale" image (article from 2017). — [Baymard](https://baymard.com/blog/in-scale-product-images)
- Products that are worn — explicitly including bags, jewellery and watches — need a human-model image to convey the product (2020 article). 21% of apparel sites do not show the product on a human model. — [Baymard human model](https://baymard.com/blog/human-model), [Baymard apparel best practices](https://baymard.com/blog/apparel-5-best-practices)
- Additional images should be shown as thumbnails; 76% of mobile sites do not, and dot indicators hide which image types (in scale, included accessories) exist. — [Baymard](https://baymard.com/research-articles/always-use-thumbnails-additional-images)
- Users rely on the ratings distribution more than on individual reviews; 43% of sites have no distribution summary and, of those that do, 39% are not clickable as filters. — [Baymard](https://baymard.com/blog/current-state-ecommerce-product-page-ux)
- Apparel & accessories: 82% of sites do not give sufficient sizing information; 70% do not implement size selection as buttons (or do it incorrectly); 90% do not let users browse reviewer-submitted images; 33% do not aggregate "fit" information from reviews (an older article says 24%). — [Baymard](https://baymard.com/blog/apparel-5-best-practices), [Baymard fit subscore](https://baymard.com/research-articles/apparel-provide-aggregate-fit-subscore-in-reviews)
- Baymard's June 2026 survey of 1,922 US apparel/accessories shoppers: what they look for most in reviews is size accuracy and fit (48%), then quality and durability (43%). — [Baymard](https://baymard.com/blog/apparel-and-accessories-quantitative-ux-insights-2026)
- NN/g (research across 49 e-commerce sites): product images set expectations, and images and video should answer questions together with the description; users pick up details from images that the copy omits, so use large images and multiple views; keep a short summary near the top with a clear link to full details. — [NN/g product pages](https://www.nngroup.com/articles/ecommerce-product-pages/), [NN/g e-commerce usability](https://www.nngroup.com/articles/e-commerce-usability/)

**Product lists and filtering**
- 58% of desktop and 78% of mobile sites have "mediocre" or worse product-list UX (updated September 2025). — [Baymard](https://baymard.com/blog/current-state-product-list-and-filtering)
- 34% of sites have poor filtering; 14% do not allow selecting multiple filter values; 20-32% (depending on article version) do not keep an overview of applied filters visible; losing filter state on Back is a major frustration; on mobile, filters should be applied with an explicit "apply" action. — [Baymard filter UI](https://baymard.com/learn/ecommerce-filter-ui), [Baymard product lists](https://baymard.com/research-articles/current-state-product-list-and-filtering)
- Baymard headline guidelines: show extra images/info on hover in lists (70% of sites do not) and always provide three or more thumbnails per product in lists and search results. Supporting text not seen. — [Baymard product-list research](https://baymard.com/research/ecommerce-product-lists)

**Mobile navigation**
- NN/g: hiding navigation behind a hamburger/"Menu" reduces content discoverability and increases task time versus visible or combined navigation; recommendation is visible or combination navigation where possible. — [NN/g](https://www.nngroup.com/articles/find-navigation-mobile-even-hamburger/)
- A Waikato master's thesis found the hamburger was the most common mobile e-commerce pattern while test participants generally preferred a bottom bar. — [University of Waikato](https://researchcommons.waikato.ac.nz/entities/publication/3fa280bc-9c78-4449-b83c-6a39e93ee191)

**Checkout**
- Average documented cart abandonment: 70.22% (unweighted average of 50 studies, 2006-2025). — [Baymard](https://baymard.com/lists/cart-abandonment-rate)
- Top reason among shoppers who were not "just browsing": extra costs too high (shipping, tax, fees) — 40% on Baymard's current page (secondary sites quote 39% and 48% from other survey years). 42% of US shoppers have abandoned simply because they were browsing / not ready. — [Baymard](https://baymard.com/blog/cart-abandonment-rate)
- The average large e-commerce site can gain up to a 35% (35.26%) increase in conversion from checkout design improvements alone. — [Baymard](https://baymard.com/research-articles/ecommerce-checkout-usability-report-and-benchmark)
- Sendcloud's 2026 European study (8,000 respondents, 8 markets): 40.70% of cart abandonment is due to shipping costs higher than expected and 27.06% to delivery promises not met; 71.76% prefer free shipping over paying for next-day delivery. — [Sendcloud](https://www.sendcloud.com/es/tendencias-de-consumo-en-ecommerce/)

### Inferences
- For a bag store the Baymard findings translate into: gallery with thumbnails; at least one on-model image and one in-scale image per colour; dimensions next to the colour/size selector; shipping cost and delivery date visible before checkout; guest checkout; a ratings summary once reviews exist.
- A bottom bar or visible category links on mobile is better supported by research than a hamburger-only menu; with a small catalogue (a few categories) visible navigation is easy to achieve.

### Gaps
- Baymard's exact current list of abandonment reasons (e.g. forced account creation — quoted as 24% by secondary sources — delivery too slow, distrust with card data, complicated checkout) and its average/ideal number of form fields (secondary sources give 11.3 and 14.88, which conflict) could not be verified on Baymard's page.
- Baymard's full apparel & accessories benchmark and its mobile-navigation guidelines are paywalled; no NN/g statistics specific to filters or checkout were found.
- No Baymard finding specific to return-policy placement on the product page was retrieved.

---

## 3. Photography and content requirements for selling bags online, and evidence of effect

### Takeaway
The research-backed minimum is: multiple large images shown as thumbnails, an in-scale image, an on-model image, plus dimensions and material/origin facts. The only quantified evidence on 3D/AR found is vendor-published (Rebecca Minkoff on Shopify: +44% add-to-cart with 3D, +27% orders, +65% orders after AR); no independent evidence on returns for bags was found.

### Cited Findings
- 42% of users try to judge size from product images; 28% of sites give no in-scale image. — [Baymard](https://baymard.com/blog/in-scale-product-images)
- Bags and other worn accessories need human-model images; recommended in-scale formats are the product in a typical environment, people interacting with it, and the product in use. — [Baymard](https://baymard.com/blog/human-model), [Baymard](https://baymard.com/research-articles/in-scale-product-images)
- Baymard also has a dedicated guideline on sufficient image resolution and zoom, and on showing "included accessories" (for bags: dust bag, strap, box). Details not retrieved. — [Baymard](https://baymard.com/research-articles/ensure-sufficient-image-resolution-and-zoom)
- NN/g: large images and multiple views; images and video must answer the questions the description does not. — [NN/g](https://www.nngroup.com/articles/ecommerce-product-pages/)
- Rebecca Minkoff (Shopify Plus, 50+ product pages with 3D/AR): shoppers who interacted with a 3D model were 44% more likely to add to cart and 27% more likely to order; 65% more likely to order after viewing in AR. Self-reported by Shopify. — [Shopify](https://www.shopify.com/es-eu/case-studies/rebecca-minkoff)
- The only returns figure in Shopify's AR material is a 5% reduction for Gunner Kennels (dog crates), not a fashion product. — [Shopify](https://www.shopify.com/blog/ar-shopping)
- Polène's product pages state what the customer receives (branded dust bag and box) and origin in the spec bullets. — [Polène](https://au.polene-paris.com/products/yke-noir-graine)
- Krishaweb's 2026 roundup: the fashion sites that convert best "make the product feel real before the customer can touch it" (opinion, no data). — [Krishaweb](https://www.krishaweb.com/blog/best-fashion-website-designs.md)

### Inferences
- A practical shot list per colourway, derived from the above: front packshot, back, side/base, interior (pockets, lining), hardware/stitching close-up, on-model at two carry positions (in scale), "what fits" flat-lay, strap/dust bag/box, and a short handling video. The exact number is not prescribed by any source found.
- For a small brand, 3D/AR is an optional later phase: the supporting evidence is a single vendor case study, whereas in-scale and on-model stills are backed by usability research.

### Gaps
- No independent evidence found on the effect of image count, video, or interior shots on conversion or return rates for handbags.
- No source retrieved on the claim (often quoted) that Shopify sees "94% higher conversion with 3D/AR"; it did not appear in results and should not be cited.

---

## 4. Functional checklist (search/filter, wishlist, payments in Spain, shipping/returns, languages, email, reviews, B2B, aftercare)

### Takeaway
In Spain, card is still the main online payment method and Bizum is now the expected second option (105 million e-commerce operations in 2025); free shipping is the single most valued purchase factor (43% in IAB Spain 2026). Cross-border selling tools (Global-E) and monogramming are standard at the DTC handbag level (Mansur Gavriel).

### Cited Findings

**Market size / behaviour (Spain)**
- IAB Spain / Elogia annual e-commerce study 2026: 27.9 million online buyers aged 16-75 in Spain (27.4 million in 2025); penetration 77% of internet users. — [Marketing Directo](https://www.marketingdirecto.com/anunciantes-general/publicaciones/ecommerce-espana-compradores-entra-nueva-fase-madurez)
- Free shipping is the most valued factor (43%, +4 points year on year); three in four online buyers bought clothing, footwear or accessories online in the last twelve months. — [Marketing4eCommerce](https://marketing4ecommerce.net/la-cuarta-parte-de-los-consumidores-online-espanoles-ya-realiza-casi-todas-sus-compras-por-internet/)
- IAB Spain 2025 study: 13% of Spanish online buyers already used AI to search for products. — [Marketing4eCommerce](https://marketing4ecommerce.net/estudio-ecommerce-iab-spain-2025/)

**Payments**
- 48% of online purchases in Spain are paid by card and 29% with digital wallets (Stripe figures; vendor source). — [Stripe](https://stripe.com/es-us/resources/more/payment-methods-in-spain)
- Bizum exceeded 1,200 million operations in 2025, of which 105 million were e-commerce payments (interested source). — [Marketing4eCommerce](https://marketing4ecommerce.net/bizum-pagos-recurrentes-ecommerce/)
- Checkout.com describes Bizum as the second preferred e-commerce method in Spain after cards, offered by more than 65,000 online merchants, and claims up to 30% lower abandonment when offered (vendor claim). — [Checkout.com](https://www.checkout.com/es-es/blog/por-que-bizum-es-importante-para-el-comercio-online)
- A PaynoPain survey reports mobile payment use rising from 15% (2025) to 29% (2026). — [Marketing4eCommerce](https://marketing4ecommerce.net/el-pago-con-el-movil-se-dispara-en-espana-practicamente-duplica-su-uso-en-solo-un-ano/)

**Shipping and returns**
- Europe (Sendcloud 2026): 40.70% of abandonment from higher-than-expected shipping cost; 71.76% prefer free shipping to paid next-day. — [Sendcloud](https://www.sendcloud.com/es/tendencias-de-consumo-en-ecommerce/)
- DHL 2025: 78% of European shoppers will not buy from an online shop if they do not trust the returns provider. — [DHL](https://www.dhl.com/es-es/m/ec/conectamos/informes/2025/tendencias-en-entregas-y-devoluciones.html)
- IESE (2022): 7 in 10 Spanish online consumers return items regularly, though returns are under 10% of their purchases. — [IESE](https://www.iese.edu/es/insight/articulos/comercio-electronico-espana-2022/?print=pdf)

**Features evidenced on reference sites**
- Wishlist/favourites and country-specific storefronts: Polène. — [Polène](https://es.polene-paris.com/blogs/bags/manufacturing)
- Cross-border (Global-E), monogramming app, checkout extensibility, accessibility remediation: Mansur Gavriel. — [Sweden Unlimited](https://swedenunlimited.com/products/mansur-gavriel)
- Filters: multi-select, visible applied-filter summary, state kept on Back. — [Baymard](https://baymard.com/learn/ecommerce-filter-ui)
- Reviews: show a clickable ratings distribution and reviewer images. — [Baymard](https://baymard.com/blog/apparel-5-best-practices)

### Inferences
Checklist assembled from the findings above plus legal section 5 (items without a source here are standard practice, marked "practice"):
- **Must:** guest checkout (practice; Baymard-consistent); card + Bizum + PayPal + Apple Pay/Google Pay; total cost and delivery estimate before checkout; clear returns policy and online withdrawal function; order confirmation email within 24 h; ES + EN at least; cookie banner with equal accept/reject; consent-based analytics.
- **Should:** wishlist; back-in-stock notification; filters by colour/size/type with a small catalogue-appropriate UI; newsletter with welcome / abandoned-cart / post-purchase care flows (need marketing consent); gift wrap and gift message; care guide and repair/aftercare page (fits a manufacturer); store locator / stockists; reviews once volume exists.
- **Could / later:** BNPL (no Spain-specific adoption data found); multi-currency via a cross-border tool; monogramming; 3D/AR; a B2B/wholesale login area (relevant because the company already manufactures for other brands; no reference-site evidence gathered).
- A free-shipping threshold is the most evidence-backed commercial lever in Spain (IAB 43%; Sendcloud 40.7% abandonment).

### Gaps
- No official 2026 breakdown (Banco de España, CNMC, IAB) of payment-method share by method was retrieved; Stripe's figures are vendor data and internally inconsistent.
- No data found on BNPL (Klarna, SeQura, Aplazame) use in Spain, on delivery-time expectations, or on fashion-specific return rates in Spain.
- No evidence gathered on B2B areas, store locators, gift options or repair services on the reference sites (sites unreachable).

---

## 5. Legal requirements for an online shop in Spain / EU as of December 2026

### Takeaway
The stable core is LSSI information duties, GDPR/LOPDGDD with the AEPD cookie criteria (reject button at the same level as accept, mandatory since 11 January 2024), 14-day withdrawal, a 3-year legal guarantee (since 1 January 2022), the 30-day "prior price" rule, GPSR seller/manufacturer information in the online offer (since 13 December 2024) and Spanish leather-labelling rules. Two dated items need attention: the EU online "withdrawal function" applies from 19 June 2026 but Spain had not transposed it as of mid-2026, and Verifactu becomes mandatory on 1 January 2027 for companies. The accessibility law applies since 28 June 2025 with an exemption for micro-enterprises providing services.

### Cited Findings

**LSSI-CE and contracting**
- LSSI art. 10 requires the site to publish the provider's identification data (name, registered address, etc.); arts. 27 and 28 regulate information before contracting and confirmation after, with order confirmation by e-mail within 24 hours. — [Consumoteca](https://www.consumoteca.com/telecomunicaciones/lssi/), [Stripe LSSI explainer](https://stripe.com/en-lv/resources/more/ecommerce-law-in-spain-lssi), [ECIJA](https://www.ecija.com/actualidad-insights/requisitos-legales-en-el-mundo-e-commerce/)
- The order button must be labelled with an unambiguous formula indicating an obligation to pay (art. 8.2 Directive 2011/83/EU; CJEU C-249/21, 7 April 2022); otherwise the consumer is not bound. — [Iberley](https://www.iberley.es/noticias/el-tjue-ha-establecido-que-boton-pedido-las-compras-online-debe-indicar-que-implica-una-obligacion-pago-33625)

**Cookies / data protection**
- AEPD cookie guide (updated July 2023 to follow EDPB guidelines; criteria mandatory from 11 January 2024): accept and reject must be shown in a prominent place and format at the same level; a first-layer "Reject" button (or equivalent) is required — banners with only "Accept" and "Configure" are not valid; the reject option cannot be low-contrast or smaller; the configuration panel must allow granular accept/reject. — [AEPD press note](https://www.aepd.es/prensa-y-comunicacion/notas-de-prensa/aepd-actualiza-guia-cookies-para-adaptarla-a-nuevas-directrices-cepd), [Cuatrecasas](https://www.cuatrecasas.com/es/spain/propiedad-intelectual/art/entra-vigor-nuevo-criterio-aepd-uso-de-cookies)
- On cookie walls, the guide says the alternative to accepting cookies "does not necessarily have to be free". — [Fieldfisher](https://www.fieldfisher.com/es-es/locations/espana/actualidad/cambios-en-el-uso-de-cookies-a-partir-de-2024)

**Consumer rights**
- 14 calendar days' withdrawal for distance contracts remains in force under Real Decreto Legislativo 1/2007 (TRLGDCU). — [OCU](https://www.ocu.org/consumo-familia/compras-online/noticias/boton-desistimiento-directiva)
- Withdrawal function ("botón de desistimiento"): Directive (EU) 2023/2673 adds art. 11a to Directive 2011/83/EU, requiring an easy-to-find online withdrawal function; transposition deadline 19 December 2025; applicable from 19 June 2026; covers physical goods among others. — [ECIJA](https://www.ecija.com/actualidad-insights/nuevas-reglas-de-la-ue-relativas-al-desistimiento-en-los-contratos-celebrados-a-traves-de-interfaces-en-linea/), [iubenda](https://www.iubenda.com/es/blog/la-nueva-funcion-de-desistimiento-online-que-significa-la-directiva-ue-2023-2673-para-tu-empresa/), [Marketing4eCommerce](https://marketing4ecommerce.net/boton-desistimiento-online-normativa-ecommerce-2026/)
- Spain had **not** transposed it when it became applicable: OCU denounced the delay on 19 June 2026 and press in July 2026 still reported no transposition. — [OCU press note](https://www.ocu.org/organizacion/prensa/notas-de-prensa/2026/normabotondesistimiento190626), [Menorca.info, 18 July 2026](https://www.menorca.info/actualidad/dudas-respuestas/2026/07/18/2667119/union-europea-cambia-normas-obliga-paginas-webs-poner-boton-cancelacion-visible-para-compras-online.html); contradicted by [El Español, 3 June 2026](https://www.elespanol.com/omicrono/20260603/va-entrar-vigor-partir-junio-tiendas-online-nuevo-boton-cancelar-compra-facilmente/1003744271473_0.html), which presented it as applying in Spain from 19 June.
- The Ministry's European Consumer Centre published a withdrawal-right leaflet dated July 2026 (content not read). — [CEC España](https://portal-cec.consumo.gob.es/sites/default/files/documentos/FOLLETO_DERECHO_DESISTIMIENTO_JULIO_2026.pdf)
- Legal guarantee: 3 years for goods delivered from 1 January 2022 (Real Decreto-ley 7/2021); digital content/services 2 years; second-hand goods between 1 and 3 years; the reversal of the burden of proof was extended from six months to one or two years depending on the object. — [CEC España](https://portal-cec.consumo.gob.es/es/comunicacion/noticias/2022/espana-amplia-la-garantia-legal-minima-de-dos-tres-anos), [CEC leaflet](https://cec.consumo.gob.es/CEC/docs/documentos/folletos/Folleto_Garantia_Legal_Minima.pdf)
- A 2026 CEC news item is titled "new rights for consumers: guaranteed repair" (content not read; presumably the right-to-repair directive). — [CEC España](https://portal-cec.consumo.gob.es/es/comunicacion/noticias/2026/nuevos-derechos-para-los-consumidores-reparacion-garantizada-y)

**Price display (Omnibus)**
- Art. 20 of Ley 7/1996 (retail trade), as amended by Real Decreto-ley 24/2021 and applicable from 28 May 2022: any price-reduction announcement must show the prior price, defined as the lowest price applied to identical products in the preceding thirty days. — [Cuatrecasas](https://www.cuatrecasas.com/es/spain/art/espana-modificaciones-normativas-en-comercio-minorista-y-competencia-desleal), [Ayuntamiento de Madrid inspection protocol](https://www.madrid.es/UnidadesDescentralizadas/Consumo/EspecialInformativo/EspacioEmpresarios/02Inspecci%C3%B3n/Protocolos%202023/06%20PR_PromocionVentas2023.pdf)
- The Directorate-General for Consumer Affairs has published sanctions for Black Friday 2023 discounts whose "prior price" was not the 30-day one. — [Ministerio de Consumo note, 27 Nov 2025](https://www.dsca.gob.es/sites/default/files/consumo_masinfo/20251127%20Nota%20para%20publicar%20sanciones%20BF2023-dgc.pdf)

**Accessibility (European Accessibility Act)**
- Ley 11/2023 (BOE 9 May 2023, BOE-A-2023-11022) transposes Directive (EU) 2019/882; obligations apply from 28 June 2025 and e-commerce services to consumers are in scope. — [BOE](https://boe.es/boe/dias/2023/05/09/pdfs/BOE-A-2023-11022.pdf), [Legálitas](https://www.legalitas.com/actualidad/european-accessibility-act)
- Micro-enterprises providing services are exempt: fewer than 10 employees and annual turnover or balance sheet not exceeding EUR 2 million; Fieldfisher notes the exemption does not remove every obligation. — [Fieldfisher](https://www.fieldfisher.com/es-es/locations/espana/actualidad/accesibilidad-obligatoria-claves-de-la-transposicion-accesibility-act), [Emprendedores](https://emprendedores.es/gestion/finanzas-y-legal/empresas-verifactu-accesibilidad/)
- UNE-EN 301 549 is the technical reference standard cited for digital accessibility. — [Ayuntamiento de Madrid](https://www.madrid.es/UnidadesDescentralizadas/OfAccesibilidad/EI/RECURSOS_Y_DOCUMENTACION/INFOGRAFIAS/Ficheros%20Infograf%C3%ADas/Directiva%20Europea%20Accesibilidad.pdf)

**Product safety (GPSR, Regulation (EU) 2023/988)**
- Applies since 13 December 2024. — [CCPC Ireland](https://www.ccpc.ie/news-and-media/news/article/2024/12/13/new-eu-product-safety-laws-now-in-place)
- Art. 19 (distance sales): the online offer must clearly and visibly show the manufacturer's name, registered trade name or trade mark, and postal and electronic address; if the manufacturer is outside the EU, the EU responsible person's details; product identification including an image; and any warnings/safety information, in the language of the market. — [Fieldfisher](https://www.fieldfisher.com/en/insights/new-obligations-under-the-eu-general-product-safety-regulation), [IONOS](https://www.ionos.com/help/websites-stores/organize-websites-and-stores/product-safety-regulation-gpsr-and-company-name-stores/), [EUR-Lex consolidated text](https://eur-lex.europa.eu/eli/reg/2023/988/spa)
- The manufacturer's name, postal and electronic address must also appear on the product or, where not possible, on its packaging or an accompanying document. — [CMS](https://cms.law/en/aut/legal-updates/the-new-eu-general-product-safety-regulation-what-you-need-to-know)
- Official Q&A exist from the Commission and the Spanish ministry (FAQs dated 1 August 2025; not read). — [Commission Q&A](https://webgate.ec.europa.eu/safety/consumers/consumers_safety_gate/obligationsForBusinesses/documents/Q&A.pdf), [Ministerio de Consumo FAQs](https://www.dsca.gob.es/sites/default/files/consumo_masinfo/20250801_FAQs_RSGP.pdf)

**Leather labelling**
- Real Decreto 769/1984 reserves the names "piel", "cuero", "curtido" and "piel curtida para peletería" for products meeting its requirements; its art. 6 regulates labelling (amended by Real Decreto 165/1988). — [BOE](https://www.boe.es/eli/es/rd/1984/02/08/769/con)
- Orden of 15 February 1990 regulates labelling of leather goods and travel articles (belts, cases, other marroquinería): a composition label identifying the components, and when the outer material is leather the animal species must also be indicated. Footwear is separate (Real Decreto 1718/1995). — [BOE consolidated](https://www.boe.es/buscar/pdf/1990/BOE-A-1990-4368-consolidado.pdf), [BOE RD 1718/1995](https://www.boe.es/eli/es/rd/1995/10/27/1718)

**Digital Services Act**
- A shop selling only its own products is generally not an "online marketplace"/platform; however, functions such as hosting customer reviews can fall under the hosting-service definition. — [Freshfields](https://www.freshfields.com/en/our-thinking/blogs/technology-quotient/dsa-decoded-9-the-dsa-and-online-marketplaces-102lx12), [Chambers](https://chambers.com/articles/do-online-shops-need-to-comply-with-the-digital-services-act)
- Micro and small enterprises are exempt from the online-platform obligations (including marketplace arts. 29-32); basic intermediary duties such as a single point of contact and clear terms apply to intermediary services generally. — [AKOS](https://akos-rs.si/en/digital-services/explore/for-service-providers/obligations-of-online-marketplace-providers), [Taylor Wessing](https://www.taylorwessing.com/de/interface/2022/the-eus-digital-services-act/digital-services-act---an-overview)

**Verifactu**
- Real Decreto-ley 15/2025 (BOE 3 December 2025) postponed the obligation: 1 January 2027 for corporate-income-tax payers (companies) and 1 July 2027 for the self-employed and other taxpayers; earlier dates under RD 254/2025 were 1 January / 1 July 2026. One source reports Congress validated it on 11 December 2025. — [Noticias Jurídicas](https://noticias.juridicas.com/actualidad/noticias/20735-nueva-prorroga:-verifactu-no-sera-obligatorio-hasta-2027-para-sociedades-y-otros-contribuyentes/), [Cuatrecasas](https://www.cuatrecasas.com/es/spain/fiscalidad/art/rdl15-sistemas-informaticos-facturacion-plazo), [KPMG](https://assets.kpmg.com/content/dam/kpmgsites/es/pdf/2025/12/tax-alert-el-real-decreto-ley-15-2025-amplia-plazos-adaptacion-reglamento-verifactu.pdf.coredownload.inline.pdf)

### Inferences
- Build the online withdrawal function regardless of the Spanish transposition status: the EU date (19 June 2026) has passed, the shop will sell to other member states, and it is a small feature (a visible "Desistir del contrato" entry leading to a form with acknowledgement).
- Whether the accessibility exemption applies depends on the company's headcount and turnover, not on the web shop's size: a manufacturer with 10 or more employees or more than EUR 2 million turnover is in scope, so the shop should be built to EN 301 549 / WCAG 2.1 AA from the start. Mansur Gavriel's rebuild shows accessibility retrofits are costly.
- As manufacturer and seller at once, the brand must show its own name, postal and e-mail address on each product page (GPSR art. 19) and on the product/packaging, and state material composition and animal species (Orden 1990) — which doubles as craftsmanship content.
- Verifactu affects whichever system issues the shop's invoices from 1 January 2027 if the seller is a company: either the e-commerce platform's invoicing app or the ERP must be compliant. The shop going live close to that date should assume it applies.
- With native reviews the shop technically hosts user content; as a micro/small enterprise the DSA burden is limited to basics (contact point, terms on moderation).
- Sale prices need a stored 30-day price history per variant so the struck-through price is the legal "prior price".

### Gaps
- **Status of the Spanish transposition of Directive 2023/2673 as of December 2026 is unknown** — nothing later than July 2026 was found. Check BOE before launch.
- Sanction amounts under Ley 11/2023 and the exact wording/scope of its micro-enterprise exemption (whether a product seller's web shop counts as an exempt "service") were not verified in the BOE text.
- GPSR art. 19 and art. 9 wording was taken from law-firm summaries; the internal risk analysis / technical documentation duty for manufacturers and any SME relief were not verified.
- Whether the 1990 leather-goods labelling Orden is still in force unamended, and whether its content must be shown online (not just on the physical label), was not confirmed.
- GDPR/LOPDGDD specifics (privacy policy content, newsletter consent under LSSI art. 21, processor agreements, international transfers for US SaaS) were not researched beyond cookies.
- Not researched: ODR-platform link (believed discontinued in 2025 — unverified), packaging/EPR (Real Decreto 1055/2022) registration, VAT OSS for EU cross-border sales, right-to-repair directive details, upcoming Digital Product Passport/ESPR for textiles and leather.

---

## 6. Trust and brand elements for a manufacturer selling its own brand ("made in Spain", workshop, craftsmanship)

### Takeaway
The best-evidenced model is Polène: origin stated in every product page's spec bullets and backed by dedicated, specific pages on manufacturing, materials and the Ubrique artisans — concrete details (the wooden hammer, chrome tanning rationale, Gütermann thread) rather than generic "handcrafted" claims. Spanish peers (Hereu, Malababa, Lautem) all lead with Spanish manufacture and material provenance.

### Cited Findings
- Polène product page: "made by leather goods artisans in Ubrique, Spain" in the bullets; packaging stated. — [Polène](https://au.polene-paris.com/products/yke-noir-graine)
- Polène "Manufacturing": collaborative process among designers, model makers and leather craftsmen; describes the small wooden hammer that flattens and softens the leather. — [Polène](https://eng.polene-paris.com/blogs/bags/manufacturing)
- Polène "Materials": explains the choice of chrome tanning (more resistant to wear over time) and Gütermann threads. — [Polène](https://eng.polene-paris.com/blogs/bags/materials)
- Polène "The Artisans of Ubrique" (Hors-Champ campaign): photo story centred on artisans' hands, outside the workshop. — [Polène](https://eng.polene-paris.com/blogs/bags/hors-champ)
- Hereu: handmade in Spain by artisans, Spanish and Italian materials, sustainability and ethical production as stated focus. — [Fashion Clinic](https://fashionclinic.com/es/collections/hereu)
- Malababa: ethical manufacture in Spain; leather recovered from the food industry; dedicated sustainability journal page. — [Malababa](https://www.malababa.com/en/journal/we-are-sustainable), [The Industry Fashion](https://www.theindustry.fashion/?p=145316)
- Lautem: made in Ubrique; components named by Spanish origin (Galicia, Madrid). — [Divinity](https://divinity.es/blogs/delapestanaaltacon/marcas-bolsos-espanoles-petan-conocer_6_2482290006.html)
- Baymard 2026 survey: after fit, "quality and durability" (43%) is what accessories shoppers look for in reviews. — [Baymard](https://baymard.com/blog/apparel-and-accessories-quantitative-ux-insights-2026)
- DHL: 78% of European shoppers will not buy if they do not trust the returns provider — trust signals include logistics. — [DHL](https://www.dhl.com/es-es/m/ec/conectamos/informes/2025/tendencias-en-entregas-y-devoluciones.html)

### Inferences
- A manufacturer has an advantage most DTC brands lack: it owns the workshop. The Polène pattern can be exceeded with real workshop footage, named artisans, years in operation and the fact of producing for international houses (without naming clients if contracts forbid it).
- The legally required content (manufacturer name and address under GPSR, composition and animal species under the 1990 Orden, 3-year guarantee) can be presented as trust content on the product page rather than hidden in legal pages.
- Durability claims should be supported by a care guide and a repair/aftercare offer, since "quality and durability" is the second most sought review topic.
- Stating numbers consistently matters: Polène's own pages disagree on artisan headcount.

### Gaps
- No evidence gathered on how Loewe, Hermès, Bottega Veneta, Cuyana, DeMellier or Strathberry present craft and traceability (sites unreachable); see the unverified recollections in section 1.
- No quantitative evidence found that "made in Spain"/workshop storytelling raises conversion.
- No examples found of Ubrique workshops' own-brand sites or of Pielnoble-type makers.
