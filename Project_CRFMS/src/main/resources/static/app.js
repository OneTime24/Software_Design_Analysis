const state = {
  user: null,
  page: "dashboard",
  auth: sessionStorage.getItem("driveeasyAuth") || "",
  trackingTimer: null,
  driverGpsTimer: null
};
const rolePages = {
  CUSTOMER: [["dashboard","◫","Overview"],["search","⌕","Find a car"],["rentals","▤","My rentals"],["documents","▧","Documents"],["help","♡","Feedback & help"]],
  BRANCH_STAFF: [["operations","◫","Counter desk"],["verification","▧","Verification"],["customers","♙","Customers"],["maintenance","⚙","Maintenance"],["complaints","♡","Complaints"]],
  DRIVER: [["trips","↗","My trips"]],
  FLEET_MANAGER: [["dashboard","◫","Overview"],["fleet","▤","Fleet"],["operations","◷","Bookings"],["tracking","⌖","Live tracking"],["maintenance","⚙","Maintenance"],["complaints","♡","Complaints"],["reports","▥","Reports"]],
  ADMIN: [["dashboard","◫","Overview"],["fleet","▤","Fleet"],["operations","◷","Bookings"],["tracking","⌖","Live tracking"],["maintenance","⚙","Maintenance"],["users","♙","Accounts"],["complaints","♡","Complaints"],["reports","▥","Reports"]]
};
const vehicleImages = {
  ECONOMY: "/images/cars/economy.svg",
  SEDAN: "/images/cars/sedan.svg",
  SUV: "/images/cars/suv.svg",
  VAN: "/images/cars/van.svg",
  LUXURY: "/images/cars/luxury.svg"
};
const $ = (selector, root=document) => root.querySelector(selector);
const $$ = (selector, root=document) => [...root.querySelectorAll(selector)];
const esc = value => String(value ?? "").replace(/[&<>"']/g, char => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[char]));
const cash = value => "Rs. " + Number(value || 0).toLocaleString("en-PK");
const pretty = value => String(value || "").toLowerCase().replaceAll("_"," ").replace(/\b\w/g, char => char.toUpperCase());
const dateText = value => value ? new Date(value).toLocaleString("en-PK",{dateStyle:"medium",timeStyle:"short"}) : "—";
function safeImage(value, fallback) {
  try {
    const url=new URL(value||fallback,location.origin);
    return ["http:","https:"].includes(url.protocol)?url.href:fallback;
  } catch { return fallback; }
}

async function request(path, options={}) {
  const headers = new Headers(options.headers || {});
  if (state.auth && !headers.has("Authorization")) headers.set("Authorization", `Basic ${state.auth}`);
  if (options.body && !(options.body instanceof FormData) && !headers.has("Content-Type")) headers.set("Content-Type","application/json");
  const response = await fetch(path, {...options,headers});
  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    try { message = (await response.json()).error || message; } catch {}
    if (response.status === 401 && state.auth) logout(false);
    throw new Error(message);
  }
  if (response.status === 204) return null;
  const type = response.headers.get("content-type") || "";
  return type.includes("application/json") ? response.json() : response.text();
}
function openInspectionDatabase() {
  return new Promise((resolve,reject)=>{
    const request=indexedDB.open("driveeasy-offline-inspections",1);
    request.onupgradeneeded=()=>request.result.createObjectStore("queue",{keyPath:"key"});
    request.onsuccess=()=>resolve(request.result);
    request.onerror=()=>reject(request.error||new Error("Offline storage is unavailable."));
  });
}
async function queuedInspections() {
  const db=await openInspectionDatabase();
  return new Promise((resolve,reject)=>{
    const request=db.transaction("queue","readonly").objectStore("queue").getAll();
    request.onsuccess=()=>resolve(request.result);
    request.onerror=()=>reject(request.error||new Error("Could not read offline inspections."));
  });
}
async function storeOfflineInspection(bookingId,isReturn,form) {
  const formData=new FormData(form);
  const fields={};
  for(const [key,value] of formData.entries())if(key!=="photos")fields[key]=value;
  const photos=Array.from(form.elements.photos.files).map(file=>({name:file.name,type:file.type,blob:file}));
  const record={key:`${bookingId}-${isReturn?"return":"pickup"}`,bookingId,type:isReturn?"return":"pickup",fields,photos};
  const db=await openInspectionDatabase();
  return new Promise((resolve,reject)=>{
    const transaction=db.transaction("queue","readwrite");
    transaction.objectStore("queue").put(record);
    transaction.oncomplete=()=>resolve();
    transaction.onerror=()=>reject(transaction.error||new Error("Could not save this inspection offline."));
  });
}
async function deleteQueuedInspection(key) {
  const db=await openInspectionDatabase();
  return new Promise((resolve,reject)=>{
    const transaction=db.transaction("queue","readwrite");
    transaction.objectStore("queue").delete(key);
    transaction.oncomplete=()=>resolve();
    transaction.onerror=()=>reject(transaction.error||new Error("Could not remove the synced inspection."));
  });
}
async function syncOfflineInspections() {
  if(!navigator.onLine||!state.auth||!state.user||!["BRANCH_STAFF","ADMIN"].includes(state.user.role))return;
  let synced=0;
  try {
    for(const item of await queuedInspections()) {
      const active=await request("/api/bookings/active");
      const booking=active.find(row=>String(row.id)===String(item.bookingId));
      if(!booking||(item.type==="pickup"&&["PICKED_UP","COMPLETED"].includes(booking.status))
          ||(item.type==="return"&&booking.status==="COMPLETED")) {
        await deleteQueuedInspection(item.key);
        synced++;
        continue;
      }
      if((item.type==="pickup"&&booking.status!=="CONFIRMED")
          ||(item.type==="return"&&booking.status!=="PICKED_UP"))continue;
      const body=new FormData();
      for(const [key,value] of Object.entries(item.fields))body.append(key,value);
      for(const photo of item.photos)body.append("photos",photo.blob,photo.name);
      await request(`/api/bookings/${item.bookingId}/${item.type}`,{method:"POST",body});
      await deleteQueuedInspection(item.key);
      synced++;
    }
    if(synced)toast(`${synced} offline inspection${synced===1?"":"s"} synced.`);
  } catch(error) {
    if(navigator.onLine&&!(error instanceof TypeError))toast(`Offline inspection sync paused: ${error.message}`,true);
  }
}
async function protectedImage(path) {
  const headers=state.auth?{Authorization:`Basic ${state.auth}`}:{};
  const response=await fetch(path,{headers});
  if(!response.ok)throw new Error(`Image unavailable (${response.status})`);
  return URL.createObjectURL(await response.blob());
}

function toast(message,error=false) {
  const box=$("#toast"); box.textContent=message; box.className=`toast show${error?" error":""}`;
  clearTimeout(toast.timer); toast.timer=setTimeout(()=>box.className="toast",3400);
}
function showAuth(register=false) {
  $("#auth").hidden=false; $("#app").hidden=true;
  $("#loginPanel").hidden=register; $("#registerPanel").hidden=!register;
}
function logout(showMessage=true) {
  sessionStorage.removeItem("driveeasyAuth"); state.auth=""; state.user=null;
  showAuth(false); if(showMessage) toast("You have signed out.");
}
async function signIn(email,password) {
  const response=await fetch("/api/auth/login",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({email,password})});
  if(!response.ok) throw new Error("Email or password is incorrect.");
  state.auth=btoa(`${email}:${password}`); sessionStorage.setItem("driveeasyAuth",state.auth);
  state.user=await request("/api/auth/me");
  $("#auth").hidden=true; $("#app").hidden=false; buildNavigation(); openPage("dashboard");syncOfflineInspections();
}
function buildNavigation() {
  const links=rolePages[state.user.role] || [];
  $("#navigation").innerHTML=links.map(([key,icon,label])=>`<button class="nav-link${key===state.page?" active":""}" data-page="${key}"><span class="nav-symbol">${icon}</span><span>${label}</span></button>`).join("");
  $("#userName").textContent=state.user.name;
  $("#userRole").textContent=pretty(state.user.role);
  $("#avatar").textContent=(state.user.name||"?").split(/\s+/).map(part=>part[0]).slice(0,2).join("").toUpperCase();
}
function heading(kicker,title,subtitle,action="") {
  return `<div class="page-heading"><div><p class="eyebrow">${esc(kicker)}</p><h1>${esc(title)}</h1><p>${esc(subtitle)}</p></div>${action}</div>`;
}
function metric(label,value,note,icon) {
  return `<article class="metric-card"><div class="metric-head"><span>${esc(label)}</span><span class="metric-icon">${icon}</span></div><div class="metric-value">${esc(value)}</div><div class="metric-note">${esc(note)}</div></article>`;
}
function status(value) { return `<span class="status ${esc(String(value||"").toLowerCase())}">${esc(pretty(value))}</span>`; }
function empty(title,message) { return `<div class="empty-state"><strong>${esc(title)}</strong>${esc(message)}</div>`; }
function fmtInputDate(date) {
  const d=new Date(date.getTime()-date.getTimezoneOffset()*60000); return d.toISOString().slice(0,16);
}
function setDefaultDates() {
  const now=new Date(); now.setDate(now.getDate()+1); now.setHours(10,0,0,0);
  const later=new Date(now); later.setDate(later.getDate()+2);
  $("#pickupAt").value=fmtInputDate(now); $("#returnAt").value=fmtInputDate(later);
}
async function openPage(page) {
  if(page!=="tracking"&&state.trackingTimer){clearInterval(state.trackingTimer);state.trackingTimer=null;}
  if(page!=="trips"&&state.driverGpsTimer){clearInterval(state.driverGpsTimer);state.driverGpsTimer=null;}
  state.page=page; buildNavigation(); $("#breadcrumb").textContent=(rolePages[state.user.role]||[]).find(item=>item[0]===page)?.[2]||"Workspace";
  $("#page").innerHTML='<div class="loading">Loading your workspace…</div>';
  try {
    const renderers={dashboard:dashboardPage,search:searchPage,rentals:rentalsPage,documents:documentsPage,
      help:helpPage,operations:operationsPage,verification:verificationPage,customers:customersPage,maintenance:maintenancePage,
      complaints:complaintsPage,fleet:fleetPage,users:usersPage,reports:reportsPage,trips:tripsPage,
      tracking:trackingPage};
    await (renderers[page]||dashboardPage)();
  } catch(error) { $("#page").innerHTML=`<div class="panel">${empty("Could not load this page",error.message)}</div>`; }
}
async function dashboardPage() {
  const d=await request("/api/dashboard"); let cards="";
  if(d.role==="CUSTOMER") cards=metric("All bookings",d.bookings,"Your rental history","▤")+metric("Active rentals",d.activeBookings,"Bookings in progress","↗");
  else if(d.role==="BRANCH_STAFF") cards=metric("Pending verification",d.pendingDocuments,"Documents to review","▧")+metric("Active rentals",d.activeRentals,"Vehicles currently out","↗")+metric("Open bookings",d.bookings,"Awaiting pickup or review","▤");
  else if(d.role==="DRIVER"){await tripsPage();return;}
  else cards=metric("Revenue",cash(d.revenue),"Completed rental invoices","↗")+metric("Active rentals",d.activeRentals,"Currently on rent","▤")+metric("Late returns",d.lateRentals,"Past booked return time","◷")+metric("Fleet usage",`${Number(d.fleetUsage||0)}%`,"Vehicles currently rented","⌖")+metric("Pending maintenance",d.pendingMaintenance,"Due soon or at mileage","⚙");
  let extra="";
  if(d.revenueByBranch) {
    const popularVehicles=Array.isArray(d.popularVehicles)?d.popularVehicles:[];
    extra=`<div class="split-grid"><section class="panel"><div class="panel-heading"><div><h2>Revenue by branch</h2><p>Rental invoice totals</p></div></div>${barRows(d.revenueByBranch,"branch","revenue")}</section><section class="panel"><div class="panel-heading"><div><h2>Most rented vehicles</h2><p>Based on recorded bookings</p></div></div>${popularVehicles.length?popularVehicles.map(v=>`<div class="trip-card"><div><div class="trip-title">${esc(v.make)} ${esc(v.model)}</div><p>Rental history</p></div><strong>${v.rentals} trips</strong></div>`).join(""):empty("No bookings yet","Rental popularity appears after the first booking.")}</section></div>`;
  }
  let notes=[];
  try { notes=await request("/api/notifications"); } catch { notes=null; }
  $("#page").innerHTML=heading("YOUR DRIVEEASY","Good to see you, "+state.user.name.split(" ")[0],"Your rental workspace is all set.")
    +`<div class="cards">${cards}</div>${extra}<section class="panel"><div class="panel-heading"><div><h2>Recent notifications</h2><p>Updates about your account and rentals</p></div></div>${notes===null?empty("Notifications unavailable","Your overview is still available; try refreshing notifications later."):notes.length?`<div class="notice-list">${notes.slice(0,5).map(n=>`<div class="notice">${esc(n.message)}<small>${dateText(n.created_at)}</small></div>`).join("")}</div>`:empty("You’re all caught up","New booking and service updates will appear here.")}</section>`;
}
function barRows(rows,label,value) {
  if(!rows.length)return empty("No data yet","Branch statistics will show here.");
  const maximum=Math.max(1,...rows.map(row=>Number(row[value])));
  return rows.map(row=>`<div class="trip-card"><div class="trip-title">${esc(row[label])}</div><div style="width:48%;text-align:right"><strong>${cash(row[value])}</strong><div style="height:4px;background:#eaf0eb;border-radius:5px;margin-top:7px"><span style="display:block;width:${Math.round(Number(row[value])/maximum*100)}%;height:100%;background:#5b9777;border-radius:5px"></span></div></div></div>`).join("");
}
async function searchPage() {
  const [branches,categories]=await Promise.all([request("/api/branches"),request("/api/categories")]);
  $("#page").innerHTML=heading("FIND YOUR RIDE","The road is calling.","Choose dates and filters to find an available car.")
    +`<form id="searchForm" class="panel"><div class="filter-grid search-grid">
      <div class="field"><label>City</label><select name="city"><option value="">All cities</option>${[...new Set(branches.map(b=>b.city))].map(c=>`<option>${esc(c)}</option>`).join("")}</select></div>
      <div class="field"><label>Branch</label><select name="branchId"><option value="">All branches</option>${branches.map(b=>`<option value="${b.id}">${esc(b.name)}</option>`).join("")}</select></div>
      <div class="field"><label>Pickup</label><input id="pickupAt" name="pickupAt" type="datetime-local" required></div>
      <div class="field"><label>Return</label><input id="returnAt" name="returnAt" type="datetime-local" required></div>
      <div class="field"><label>Category</label><select name="category"><option value="">Any category</option>${categories.map(c=>`<option value="${esc(c.category)}">${esc(c.name)}</option>`).join("")}</select></div>
      <div class="field"><label>Transmission</label><select name="transmission"><option value="">Any</option><option>AUTOMATIC</option><option>MANUAL</option></select></div>
      <button class="button button-dark" type="submit">Search cars <span>→</span></button></div>
      <div class="filter-grid" style="grid-template-columns:1fr 1fr;max-width:430px;margin-top:13px"><div class="field"><label>Min. daily rate (Rs.)</label><input name="minPrice" type="number" min="0" placeholder="Any"></div><div class="field"><label>Max. daily rate (Rs.)</label><input name="maxPrice" type="number" min="0" placeholder="Any"></div></div></form>
      <div class="panel-heading"><div><h2>Available cars</h2><p id="searchCount">Browse our fleet to get started.</p></div></div><div id="vehicleResults" class="vehicle-grid"></div>`;
  setDefaultDates(); $("#searchForm").requestSubmit();
}
async function runSearch(form) {
  const data=Object.fromEntries(new FormData(form)); const params=new URLSearchParams();
  for(const [key,value] of Object.entries(data))if(value)params.set(key,value);
  const vehicles=await request(`/api/vehicles/search?${params}`); $("#searchCount").textContent=`${vehicles.length} car${vehicles.length===1?"":"s"} match your trip`;
  $("#vehicleResults").innerHTML=vehicles.length?vehicles.map(v=>`<article class="vehicle-card">
    <div class="vehicle-image"><img src="${esc(safeImage(v.image_url,vehicleImages[String(v.category||"").toUpperCase()]||vehicleImages.SEDAN))}" alt="${esc(v.make)} ${esc(v.model)}"><span class="vehicle-tag">${esc(pretty(v.category))}</span></div>
    <div class="vehicle-body"><div class="vehicle-title"><div><h3>${esc(v.make)} ${esc(v.model)}</h3><small>${esc(v.registration_no)} · ${esc(pretty(v.transmission))}</small></div><div class="price">${cash(v.estimated_daily_rate)}<small> / day</small></div></div>
    <div class="vehicle-specs"><span>⌖ ${esc(v.city)}</span><span>◷ ${Number(v.mileage).toLocaleString()} km</span><span>${esc(v.branch_name)}</span></div>
    <button class="button button-dark button-small" data-book="${v.id}" data-branch="${v.branch_id}">Choose this car <span>→</span></button></div></article>`).join(""):empty("No cars available for those filters","Try another branch, category, or date range.");
}
async function rentalsPage() {
  const rows=await request("/api/bookings/mine");
  $("#page").innerHTML=heading("YOUR BOOKINGS","My rentals","Track bookings, agreements, and return invoices.")
    +`<section class="panel"><div class="panel-heading"><div><h2>Rental history</h2><p>Your bookings and their latest status</p></div></div>${rows.length?`<div class="table-wrap"><table><thead><tr><th>Rental</th><th>Dates</th><th>Branches</th><th>Deposit</th><th>Status</th><th>Action</th></tr></thead><tbody>${rows.map(b=>`<tr><td><strong>${esc(b.make)} ${esc(b.model)}</strong><br><small>${esc(b.registration_no)} · ${pretty(b.drive_type)}</small></td><td>${dateText(b.pickup_at)}<br>to ${dateText(b.return_at)}</td><td>${esc(b.pickup_branch)}<br>→ ${esc(b.return_branch)}</td><td>${cash(b.deposit)}</td><td>${status(b.status)}</td><td>${["CONFIRMED","PENDING_VERIFICATION"].includes(b.status)?`<button class="button button-outline button-small" data-change-dates="${b.id}" data-booking-start="${esc(b.pickup_at)}" data-booking-end="${esc(b.return_at)}">Change dates</button>`:""}${b.status==="CONFIRMED"?`<button class="button button-outline button-small" data-agreement="${b.id}">Sign agreement</button>`:""}${["CONFIRMED","PENDING_VERIFICATION"].includes(b.status)?`<button class="button button-danger button-small" data-cancel="${b.id}">Cancel</button>`:""}${b.invoice_id?`<button class="button button-outline button-small" data-invoice="${b.id}">Invoice ${cash(b.total_amount)}</button>`:""}</td></tr>`).join("")}</tbody></table></div>`:empty("Your next trip is waiting","Search the fleet and book a car when you're ready.")}</section>`;
}
async function documentsPage() {
  const d=await request("/api/auth/me"); let docStatus="Not submitted";
  try {const list=await request("/api/documents/status");docStatus=list.status;} catch {}
  $("#page").innerHTML=heading("CUSTOMER VERIFICATION","Your documents","Upload clear images of your CNIC and driving license for branch review.")
    +`<div class="split-grid"><section class="panel"><div class="panel-heading"><div><h2>Verification status</h2><p>Documents are encrypted when stored.</p></div>${status(docStatus)}</div><p class="muted" style="font-size:12px">Self-drive rentals require an approved license, age 21+, and a license valid through pickup.</p>
      <form id="documentsForm" class="stack-form"><label>CNIC front image<input name="cnicFront" type="file" accept="image/*" required></label><label>CNIC back image<input name="cnicBack" type="file" accept="image/*" required></label><label>Driving license image<input name="license" type="file" accept="image/*" required></label><button class="button button-dark" type="submit">Securely upload documents <span>→</span></button></form></section>
      <section class="panel"><div class="panel-heading"><div><h2>Verification checklist</h2><p>Help us review your documents quickly.</p></div></div><div class="notice-list"><div class="notice">Images should be clear, readable, and in JPG or PNG format.</div><div class="notice">Your name and CNIC should match your customer account.</div><div class="notice">For self-drive rentals, you must be at least 21 on pickup and your license must remain valid through return.</div></div></section></div>`;
}
async function helpPage() {
  const complaints=await request("/api/complaints");
  const completed=await request("/api/bookings/mine");
  $("#page").innerHTML=heading("WE’RE LISTENING","Feedback & support","Tell us how we did or let our branch team know how we can help.")
    +`<div class="split-grid"><section class="panel"><div class="panel-heading"><div><h2>Rate a rental</h2><p>Feedback is available after a rental is complete.</p></div></div><form id="feedbackForm" class="stack-form"><label>Completed booking<select name="bookingId" required>${completed.filter(b=>b.status==="COMPLETED").map(b=>`<option value="${b.id}">#${b.id} — ${esc(b.make)} ${esc(b.model)}</option>`).join("")}</select></label><label>Rating<select name="rating"><option value="5">★★★★★ — Excellent</option><option value="4">★★★★ — Good</option><option value="3">★★★ — Okay</option><option value="2">★★ — Could be better</option><option value="1">★ — Poor</option></select></label><label>Comment<textarea name="comment" rows="3"></textarea></label><button class="button button-dark" type="submit">Send feedback</button></form></section>
    <section class="panel"><div class="panel-heading"><div><h2>File a complaint</h2><p>Our branch team will follow up on your concern.</p></div></div><form id="complaintForm" class="stack-form"><label>Related booking<select name="bookingId"><option value="">Not related to a booking</option>${completed.map(b=>`<option value="${b.id}">#${b.id} — ${esc(b.make)} ${esc(b.model)}</option>`).join("")}</select></label><label>Subject<input name="subject" required></label><label>What happened?<textarea name="description" rows="3" required></textarea></label><button class="button button-dark" type="submit">Submit complaint</button></form></section></div>
    <section class="panel"><div class="panel-heading"><div><h2>Your support requests</h2><p>Updates from the DriveEasy team</p></div></div>${complaints.length?complaints.map(c=>`<div class="review-card"><h3>${esc(c.subject)} ${status(c.status)}</h3><p>${esc(c.description)}</p>${c.resolution?`<p><strong>Resolution:</strong> ${esc(c.resolution)}</p>`:""}</div>`).join(""):empty("No support requests yet","Your submitted complaints will show here.")}</section>`;
}
async function operationsPage() {
  const rows=await request("/api/bookings/active"); const staff=state.user.role==="BRANCH_STAFF"||state.user.role==="ADMIN";
  $("#page").innerHTML=heading("RENTAL OPERATIONS","Counter desk","Review, prepare, and complete rentals.")
    +`<section class="panel"><div class="panel-heading"><div><h2>Active bookings</h2><p>Bookings awaiting verification, pickup, or return</p></div><button class="button button-outline button-small" data-refresh>Refresh</button></div>${rows.length?`<div class="table-wrap"><table><thead><tr><th>Customer / car</th><th>Rental dates</th><th>Drive type</th><th>Agreement</th><th>Status</th><th>Action</th></tr></thead><tbody>${rows.map(b=>`<tr><td><strong>${esc(b.customer_name)}</strong><br>${esc(b.customer_mobile)}<br><small>${esc(b.make)} ${esc(b.model)} · ${esc(b.registration_no)}</small></td><td>${dateText(b.pickup_at)}<br>to ${dateText(b.return_at)}</td><td>${pretty(b.drive_type)}</td><td>${b.agreement_signed?"Signed":"Awaiting signature"}</td><td>${status(b.status)}</td><td><div class="action-row">${b.drive_type==="WITH_DRIVER"?`<button class="button button-outline button-small" data-assign="${b.id}">Assign driver</button>`:""}${staff&&b.status==="CONFIRMED"?`<button class="button button-dark button-small" data-pickup="${b.id}">Record pickup</button>`:""}${staff&&b.status==="PICKED_UP"?`<button class="button button-dark button-small" data-return="${b.id}">Record return</button>`:""}</div></td></tr>`).join("")}</tbody></table></div>`:empty("No active rentals","New bookings and rentals will appear here.")}</section>`;
}
async function verificationPage() {
  const rows=await request("/api/documents/pending");
  $("#page").innerHTML=heading("CUSTOMER VERIFICATION","Document review","Check uploaded CNIC and driving license before confirming a booking.")
    +`<section class="panel"><div class="panel-heading"><div><h2>Waiting for review</h2><p>Document images are encrypted at rest and shown only to authorized staff.</p></div></div>${rows.length?rows.map(d=>`<article class="review-card"><h3>${esc(d.customer_name)} <small class="muted">#${d.customer_id}</small></h3><p>${esc(d.email)} · CNIC ${esc(d.cnic||"not provided")}</p><div class="doc-previews">${[["cnic-front","CNIC front"],["cnic-back","CNIC back"],["license","Driving license"]].map(([kind,label])=>`<div class="doc-preview"><small>${label}</small><div data-document-preview="${d.id}-${kind}">Loading image…</div></div>`).join("")}</div>${status(d.status)}<div class="action-row" style="margin-top:12px"><button class="button button-dark button-small" data-review="${d.id}" data-approve="true">Approve</button><button class="button button-danger button-small" data-review="${d.id}" data-approve="false">Reject</button></div></article>`).join(""):empty("No documents waiting","New customer submissions will appear here.")}</section>`;
  for(const d of rows)for(const [kind] of [["cnic-front"],["cnic-back"],["license"]]){
    const target=$(`[data-document-preview="${d.id}-${kind}"]`);if(!target)continue;
    try{const img=document.createElement("img");img.src=await protectedImage(`/api/documents/${d.id}/${kind}`);img.alt=kind;target.replaceChildren(img);}
    catch{target.textContent="Image could not be loaded";}
  }
}
async function customersPage() {
  const rows=await request("/api/customers");
  $("#page").innerHTML=heading("CUSTOMER ACCOUNTS","Customers","Review customer access and manage blacklisting.")
    +`<section class="panel"><div class="panel-heading"><div><h2>Customer accounts</h2><p>${rows.length} registered customers</p></div></div>${rows.length?`<div class="table-wrap"><table><thead><tr><th>Name</th><th>Contact</th><th>Account</th><th>Blacklisted</th><th>Action</th></tr></thead><tbody>${rows.map(c=>`<tr><td>${esc(c.name)}</td><td>${esc(c.email)}<br>${esc(c.mobile)}</td><td>${status(c.status)}</td><td>${c.blacklisted?"Yes":"No"}</td><td><button class="button ${c.blacklisted?"button-outline":"button-danger"} button-small" data-customer-blacklist="${c.id}" data-blacklisted="${!c.blacklisted}">${c.blacklisted?"Remove blacklist":"Blacklist"}</button></td></tr>`).join("")}</tbody></table></div>`:empty("No customers yet","Customer accounts created through sign-up will appear here.")}</section>`;
}
async function maintenancePage() {
  const [vehicles,rows]=await Promise.all([request("/api/vehicles"),request("/api/maintenance")]);
  const form=(state.user.role==="ADMIN"||state.user.role==="FLEET_MANAGER")?`<section class="panel"><div class="panel-heading"><div><h2>Schedule a service</h2><p>Service scheduling takes the vehicle out of search until work is completed.</p></div></div><form id="maintenanceForm" class="inline-form"><div class="field"><label>Vehicle</label><select name="vehicleId">${vehicles.map(v=>`<option value="${v.id}">${esc(v.registration_no)} — ${esc(v.make)} ${esc(v.model)}</option>`).join("")}</select></div><div class="field"><label>Service due date</label><input name="dueDate" type="date"></div><div class="field"><label>Due odometer (km)</label><input name="dueKm" type="number" min="1"></div><div class="field" style="grid-column:span 2"><label>Service description</label><input name="description" required></div><button class="button button-dark" type="submit">Schedule service</button></form></section>`:"";
  $("#page").innerHTML=heading("FLEET CARE","Maintenance","Service schedules, work history, and vehicles needing attention.")+form
    +`<section class="panel"><div class="panel-heading"><div><h2>Maintenance schedule</h2><p>Due dates and odometer targets</p></div></div>${rows.length?`<div class="table-wrap"><table><thead><tr><th>Vehicle</th><th>Service</th><th>Due</th><th>Cost</th><th>Status</th><th></th></tr></thead><tbody>${rows.map(m=>`<tr><td>${esc(m.registration_no)}<br>${esc(m.make)} ${esc(m.model)}</td><td>${esc(m.description)}</td><td>${m.due_date||"—"}<br>${m.due_km?`${Number(m.due_km).toLocaleString()} km`:""}</td><td>${cash(m.cost)}</td><td>${status(m.status)}</td><td>${m.status==="SCHEDULED"?`<button class="button button-outline button-small" data-complete-maintenance="${m.id}">Complete</button>`:""}</td></tr>`).join("")}</tbody></table></div>`:empty("No service records yet","Set up a service date or mileage target.")}</section>`;
}
async function fleetPage() {
  const [rows,branches,categories]=await Promise.all([request("/api/vehicles"),request("/api/branches"),state.user.role==="ADMIN"?request("/api/categories/all"):request("/api/categories")]);
  const admin=state.user.role==="ADMIN";
  $("#page").innerHTML=heading("FLEET MANAGEMENT","DriveEasy fleet","Manage the vehicles available across your branches.",admin?'<button class="button button-dark" id="addVehicle">+ Add a vehicle</button>':"")
    +`<section class="panel"><div class="panel-heading"><div><h2>Vehicles</h2><p>${rows.length} vehicles on the fleet register</p></div></div>${rows.length?`<div class="table-wrap"><table><thead><tr><th>Vehicle</th><th>Category</th><th>Branch</th><th>Rental rate / day</th><th>Transmission</th><th>Status</th><th>Odometer</th>${admin?"<th>Action</th>":""}</tr></thead><tbody>${rows.map(v=>`<tr><td><strong>${esc(v.registration_no)}</strong><br>${esc(v.make)} ${esc(v.model)}</td><td>${pretty(v.category)}</td><td>${esc(v.branch_name)}</td><td>${cash(v.estimated_daily_rate)}</td><td>${pretty(v.transmission)}</td><td>${status(v.status)}</td><td>${Number(v.mileage).toLocaleString()} km</td>${admin?`<td><div class="action-row"><button class="button button-outline button-small" data-edit-vehicle="${v.id}">Edit</button><button class="button button-danger button-small" data-disable-vehicle="${v.id}">Disable</button></div></td>`:""}</tr>`).join("")}</tbody></table></div>`:empty("No vehicles","Add fleet vehicles to start taking bookings.")}</section>
    ${admin?`<section class="panel"><div class="panel-heading"><div><h2>Branches</h2><p>Locations where customers collect and return vehicles</p></div><button class="button button-outline button-small" id="addBranch">+ Add branch</button></div>${branches.map(b=>`<div class="trip-card"><div><div class="trip-title">${esc(b.name)}</div><p>${esc(b.city)} · ${esc(b.address)}</p></div><button class="button button-outline button-small" data-edit-branch="${b.id}" data-name="${esc(b.name)}" data-city="${esc(b.city)}" data-address="${esc(b.address)}">Edit</button></div>`).join("")}</section>
    <section class="panel"><div class="panel-heading"><div><h2>Vehicle categories & rental rates</h2><p>Set each category's daily rate multiplier and add-on</p></div></div>
    <form id="categoryForm" class="inline-form"><div class="field"><label>Category key</label><input name="category" pattern="[A-Za-z][A-Za-z0-9_]{1,29}" required></div><div class="field"><label>Display name</label><input name="name" required></div><div class="field"><label>Daily multiplier</label><input name="dailyMultiplier" type="number" min="0.001" step="0.001" value="1" required></div><div class="field"><label>Daily add-on (Rs.)</label><input name="dailyAddon" type="number" min="0" step="0.01" value="0" required></div><button class="button button-dark" type="submit">Add category</button></form>
    ${categories.map(c=>`<form class="trip-card category-rate-form" data-category="${esc(c.category)}"><label>${esc(c.category)}<input name="name" value="${esc(c.name)}" required></label><label>Daily multiplier<input name="dailyMultiplier" type="number" min="0.001" step="0.001" value="${esc(c.daily_multiplier)}" required></label><label>Daily add-on (Rs.)<input name="dailyAddon" type="number" min="0" step="0.01" value="${esc(c.daily_addon)}" required></label><label>Active<select name="active"><option value="true" ${c.active?"selected":""}>Yes</option><option value="false" ${!c.active?"selected":""}>No</option></select></label><button class="button button-outline button-small" type="submit">Save</button></form>`).join("")}</section>`:""}`;
}
async function usersPage() {
  const rows=await request("/api/users");
  $("#page").innerHTML=heading("ACCOUNT ADMIN","Accounts & access","Review role access, disable accounts, and blacklist customers.",'<button class="button button-dark" id="addUser">+ Add account</button>')
    +`<section class="panel"><div class="panel-heading"><div><h2>User accounts</h2><p>${rows.length} system users</p></div></div><div class="table-wrap"><table><thead><tr><th>Name</th><th>Contact</th><th>Role</th><th>Status</th><th>Blacklisted</th><th>Actions</th></tr></thead><tbody>${rows.map(u=>`<tr><td>${esc(u.name)}</td><td>${esc(u.email)}<br>${esc(u.mobile)}</td><td>${pretty(u.role)}</td><td>${status(u.status)}</td><td>${u.blacklisted?"Yes":"No"}</td><td><div class="action-row"><button class="button button-outline button-small" data-user-active="${u.id}" data-active="${u.status==="ACTIVE"?"false":"true"}" data-blacklisted="${u.blacklisted}">${u.status==="ACTIVE"?"Disable":"Enable"}</button>${u.role==="CUSTOMER"?`<button class="button button-danger button-small" data-blacklist="${u.id}" data-blacklisted="${!u.blacklisted}">${u.blacklisted?"Unblock":"Blacklist"}</button>`:""}</div></td></tr>`).join("")}</tbody></table></div></section>`;
}
async function complaintsPage() {
  const rows=await request("/api/complaints"); const staff=state.user.role!=="CUSTOMER";
  $("#page").innerHTML=heading("CUSTOMER CARE","Complaints","Keep customer issues visible and close the loop with a clear resolution.")
    +`<section class="panel"><div class="panel-heading"><div><h2>Requests</h2><p>${rows.filter(c=>c.status==="OPEN").length} open issues</p></div></div>${rows.length?rows.map(c=>`<article class="review-card"><div class="panel-heading"><h3>${esc(c.subject)} ${status(c.status)}</h3><small class="muted">${esc(c.customer_name||"Your request")} · ${dateText(c.created_at)}</small></div><p>${esc(c.description)}</p>${c.resolution?`<p><strong>Resolution:</strong> ${esc(c.resolution)}</p>`:staff&&c.status==="OPEN"?`<button class="button button-dark button-small" data-resolve="${c.id}">Resolve complaint</button>`:""}</article>`).join(""):empty("No complaints","New customer complaints will appear here.")}</section>`;
}
async function reportsPage() {
  const [d,maintenance]=await Promise.all([request("/api/dashboard"),request("/api/maintenance")]);
  $("#page").innerHTML=heading("FLEET INTELLIGENCE","Reports & insights","Revenue, fleet utilization, service alerts, and branch performance.",'<button class="button button-dark" id="exportReport">Export branch CSV ↓</button>')
    +`<div class="cards">${metric("Revenue to date",cash(d.revenue),"Finalized rental invoices","↗")}${metric("Active rentals",d.activeRentals,"Vehicles currently rented","▤")}${metric("Late rentals",d.lateRentals,"Return time has passed","◷")}${metric("Pending service",d.pendingMaintenance,"Due soon or at mileage","⚙")}</div>
    <div class="split-grid"><section class="panel"><div class="panel-heading"><div><h2>Branch revenue</h2><p>Summed from completed invoices</p></div></div>${barRows(d.revenueByBranch||[],"branch","revenue")}</section><section class="panel"><div class="panel-heading"><div><h2>Most rented vehicles</h2><p>Lifetime booking counts</p></div></div>${(d.popularVehicles||[]).map(v=>`<div class="trip-card"><div class="trip-title">${esc(v.make)} ${esc(v.model)}</div><strong>${v.rentals} bookings</strong></div>`).join("")||empty("No data yet","Completed bookings will appear here.")}</section></div>
    <section class="panel"><div class="panel-heading"><div><h2>Maintenance due soon</h2><p>Scheduled services affecting availability</p></div></div>${maintenance.filter(m=>m.status==="SCHEDULED").slice(0,6).map(m=>`<div class="trip-card"><div><div class="trip-title">${esc(m.registration_no)} · ${esc(m.description)}</div><p>${m.due_date||"Mileage target"} ${m.due_km?`· ${Number(m.due_km).toLocaleString()} km`:""}</p></div>${status(m.status)}</div>`).join("")||empty("Fleet is up to date","No scheduled maintenance is waiting.")}</section>`;
}
async function tripsPage() {
  const rows=await request("/api/drivers/trips");
  const activeTrip=rows.some(booking=>booking.status==="PICKED_UP");
  $("#page").innerHTML=heading("DRIVER WORKSPACE","My trips","Your assigned bookings and customer pickup details.")
    +`${activeTrip?'<button id="driverGpsButton" class="button button-dark" type="button">Start live location sharing</button>':""}
    <section class="panel"><div class="panel-heading"><div><h2>Trip schedule</h2><p>Update status as each pickup and drop-off is completed.</p></div></div>${rows.length?rows.map(b=>`<article class="trip-card"><div><div class="trip-title">${esc(b.make)} ${esc(b.model)} · ${esc(b.customer_name)}</div><p>${esc(b.customer_mobile)} · ${esc(b.pickup_address)}</p><p>${dateText(b.pickup_at)} → ${dateText(b.return_at)}</p></div><div class="action-row"><span>${status(b.driver_trip_status||"NOT_STARTED")}</span><button class="button button-outline button-small" data-trip-status="${b.id}" ${b.driver_trip_status==="COMPLETED"?"disabled":""}>Update trip</button></div></article>`).join(""):empty("No trips assigned","Your fleet manager will assign available trips here.")}</section>`;
  const gpsButton=$("#driverGpsButton");
  if(gpsButton&&state.driverGpsTimer)gpsButton.textContent="Stop live location sharing";
}
async function trackingPage() {
  const vehicles=await request("/api/fleet/locations");
  const selected=vehicles.find(vehicle=>String(vehicle.vehicle_id)===String(state.selectedVehicleId))
    ||vehicles.find(vehicle=>vehicle.latitude!=null)||vehicles[0];
  if(selected)state.selectedVehicleId=selected.vehicle_id;
  const hasLocation=selected&&selected.latitude!=null&&selected.longitude!=null;
  const lat=hasLocation?Number(selected.latitude):null;
  const lon=hasLocation?Number(selected.longitude):null;
  const bounds=hasLocation?`${lon-0.02}%2C${lat-0.02}%2C${lon+0.02}%2C${lat+0.02}`:"";
  const mapUrl=hasLocation
    ?`https://www.openstreetmap.org/export/embed.html?bbox=${bounds}&amp;layer=mapnik&amp;marker=${lat}%2C${lon}`
    :"";
  $("#page").innerHTML=heading("FLEET LOCATION","Live vehicle tracking","Driver location updates refresh every 20 seconds while sharing is enabled.")
    +`<div class="split-grid"><section class="panel"><div class="panel-heading"><div><h2>${hasLocation?`${esc(selected.make)} ${esc(selected.model)} · ${esc(selected.registration_no)}`:"Vehicle map"}</h2><p>${hasLocation?`Last update ${dateText(selected.updated_at)}${selected.speed_kmh==null?"":` · ${Number(selected.speed_kmh).toFixed(1)} km/h`}`:"No driver locations have been received yet."}</p></div></div>
      ${hasLocation?`<iframe title="OpenStreetMap vehicle location" src="${mapUrl}" width="100%" height="360" loading="lazy" referrerpolicy="no-referrer"></iframe>
        <p class="muted">Map provided by OpenStreetMap. Vehicle coordinates are shared with the map provider when this page loads.</p>
        <p><a class="report-link" href="https://www.openstreetmap.org/?mlat=${lat}&amp;mlon=${lon}#map=14/${lat}/${lon}" target="_blank" rel="noopener">Open this location in OpenStreetMap</a></p>`:empty("Waiting for GPS","A driver must start location sharing during an active trip.")}</section>
      <section class="panel"><div class="panel-heading"><div><h2>Fleet vehicles</h2><p>Last known position is kept if a signal is lost.</p></div></div>
      ${vehicles.length?vehicles.map(vehicle=>`<button class="trip-card track-vehicle" type="button" data-track-vehicle="${vehicle.vehicle_id}">
        <span><strong>${esc(vehicle.registration_no)} · ${esc(vehicle.make)} ${esc(vehicle.model)}</strong><small>${esc(vehicle.branch_name)} · ${vehicle.latitude==null?"No GPS location":`${Number(vehicle.latitude).toFixed(5)}, ${Number(vehicle.longitude).toFixed(5)}`}</small></span>
        <span>${vehicle.updated_at?dateText(vehicle.updated_at):"Not tracked"}</span></button>`).join(""):empty("No fleet vehicles","Add vehicles before tracking can begin.")}</section></div>`;
  if(!state.trackingTimer)state.trackingTimer=setInterval(()=>{
    if(state.page==="tracking")trackingPage().catch(error=>toast(error.message,true));
  },20_000);
}
function startDriverGpsSharing(button) {
  if(!navigator.geolocation){toast("This device does not provide GPS location.",true);return;}
  if(state.driverGpsTimer){
    clearInterval(state.driverGpsTimer);state.driverGpsTimer=null;
    button.textContent="Start live location sharing";toast("Location sharing stopped.");return;
  }
  let hasReportedError=false;
  const sendLocation=position=>{
    hasReportedError=false;
    const speed=position.coords.speed==null?null:Math.round(position.coords.speed*3.6*100)/100;
    request("/api/drivers/location",{method:"POST",body:JSON.stringify({
      latitude:position.coords.latitude,longitude:position.coords.longitude,speedKmh:speed
    })}).catch(error=>toast(`Location update failed: ${error.message}`,true));
  };
  const locate=()=>navigator.geolocation.getCurrentPosition(sendLocation,error=>{
    if(!hasReportedError){toast(`Could not read GPS location: ${error.message}`,true);hasReportedError=true;}
    if(error.code===1&&state.driverGpsTimer){clearInterval(state.driverGpsTimer);state.driverGpsTimer=null;}
  },{enableHighAccuracy:true,maximumAge:15_000,timeout:15_000});
  locate();
  state.driverGpsTimer=setInterval(locate,20_000);
  button.textContent="Stop live location sharing";
  toast("Location sharing started. Keep this page open during the trip.");
}
function formDataObject(form) {
  const result=Object.fromEntries(new FormData(form));
  for(const key of Object.keys(result)) if(result[key]==="") result[key]=null;
  return result;
}
function localToIso(value) { return value ? `${value}${value.length===16?":00":""}` : ""; }
function apiDateToInput(value) {
  const date=new Date(value);return fmtInputDate(date);
}
async function vehicleEditor(id=null) {
  const [branches,vehicles,categories]=await Promise.all([request("/api/branches"),request("/api/vehicles"),request("/api/categories/all")]);
  const vehicle=vehicles.find(item=>String(item.id)===String(id));
  const value=key=>esc(vehicle?.[key]??"");
  const availableCategories=categories.filter(category=>category.active||category.category===vehicle?.category);
  const m=modal(vehicle?"Edit fleet vehicle":"Add fleet vehicle",`<form id="vehicleEditorForm" class="stack-form">
    <label>Registration number<input name="registrationNo" value="${value("registration_no")}" required></label>
    <div class="split-grid"><label>Make<input name="make" value="${value("make")}" required></label><label>Model<input name="model" value="${value("model")}" required></label></div>
    <div class="split-grid"><label>Category<select name="category">${availableCategories.map(c=>`<option value="${esc(c.category)}" ${vehicle?.category===c.category?"selected":""}>${esc(c.name)}</option>`).join("")}</select></label><label>Branch<select name="branchId">${branches.map(b=>`<option value="${b.id}" ${String(b.id)===String(vehicle?.branch_id)?"selected":""}>${esc(b.name)}</option>`).join("")}</select></label></div>
    <div class="split-grid"><label>Daily rate (Rs.)<input name="dailyRate" type="number" min="1" value="${value("daily_rate")}" required></label><label>Transmission<select name="transmission"><option ${vehicle?.transmission==="AUTOMATIC"?"selected":""}>AUTOMATIC</option><option ${vehicle?.transmission==="MANUAL"?"selected":""}>MANUAL</option></select></label></div>
    <div class="split-grid"><label>Odometer (km)<input name="mileage" type="number" min="0" value="${value("mileage")||"0"}"></label><label>Photo URL<input name="imageUrl" value="${value("image_url")}"></label></div>
    <button class="button button-dark" type="submit">${vehicle?"Save vehicle":"Add vehicle"}</button></form>`);
  $("#vehicleEditorForm",m).addEventListener("submit",async event=>{
    event.preventDefault();const d=formDataObject(event.currentTarget);d.branchId=Number(d.branchId);d.dailyRate=Number(d.dailyRate);d.mileage=Number(d.mileage||0);
    try{await request(vehicle?`/api/vehicles/${vehicle.id}`:"/api/vehicles",{method:vehicle?"PUT":"POST",body:JSON.stringify(d)});m.remove();toast(vehicle?"Vehicle updated.":"Vehicle added.");openPage("fleet");}
    catch(error){toast(error.message,true);}
  });
}
async function accountEditor() {
  const m=modal("Create a system account",`<form id="accountEditorForm" class="stack-form">
    <label>Full name<input name="name" required></label><div class="split-grid"><label>Email<input name="email" type="email" required></label><label>Mobile<input name="mobile" required></label></div>
    <div class="split-grid"><label>Role<select name="role">${["CUSTOMER","BRANCH_STAFF","DRIVER","FLEET_MANAGER","ADMIN"].map(role=>`<option value="${role}">${pretty(role)}</option>`).join("")}</select></label><label>Initial password<input name="password" type="password" minlength="8" required></label></div>
    <div class="split-grid"><label>Birth date<input name="birthDate" type="date"></label><label>Driving license expiry<input name="licenseExpiry" type="date"></label></div>
    <label>CNIC<input name="cnic"></label><button class="button button-dark" type="submit">Create account</button></form>`);
  $("#accountEditorForm",m).addEventListener("submit",async event=>{
    event.preventDefault();const d=formDataObject(event.currentTarget);
    try{await request("/api/users",{method:"POST",body:JSON.stringify(d)});m.remove();toast("Account created.");openPage("users");}
    catch(error){toast(error.message,true);}
  });
}
function inspectionEditor(bookingId, isReturn) {
  const type=isReturn?"return":"pickup";
  const m=modal(`${isReturn?"Return":"Pickup"} inspection`,`<form id="inspectionForm" class="stack-form">
    <label>Fuel level (%)<input name="fuelLevel" type="number" min="0" max="100" value="${isReturn?"80":"100"}" required></label>
    <label>Odometer (km)<input name="odometer" type="number" min="0" value="0" required></label>
    ${isReturn?'<label>Damage charge (Rs.)<input name="damageCharge" type="number" min="0" value="0"></label>':""}
    <label>${isReturn?"Return":"Pickup"} damage notes<textarea name="damageNotes" rows="2"></textarea></label>
    <label>Condition photos (JPG, PNG, or WebP)<input name="photos" type="file" accept="image/jpeg,image/png,image/webp" multiple required></label>
    ${isReturn?'<label>Payment method<select name="paymentMethod"><option>CASH</option><option>CARD</option><option>JAZZCASH</option><option>EASYPAISA</option></select></label>':""}
    <button class="button button-dark" type="submit">Save ${type} inspection</button></form>`);
  $("#inspectionForm",m).addEventListener("submit",async event=>{
    event.preventDefault();const form=event.currentTarget;const files=form.elements.photos.files;
    if(!files.length){toast("Add at least one condition photo.",true);return;}
    try {
      const result=await request(`/api/bookings/${bookingId}/${type}`,{method:"POST",body:new FormData(form)});
      m.remove();
      if(isReturn)alert(`Invoice total: ${cash(result.total)}\nAdditional payment: ${cash(result.balanceDue)}\nDeposit refund: ${cash(result.refund)}`);
      toast(isReturn?"Return inspection and invoice saved.":"Pickup inspection recorded.");
      openPage("operations");
    } catch(error) {
      if(!navigator.onLine||error instanceof TypeError){
        try {
          await storeOfflineInspection(bookingId,isReturn,form);
          m.remove();
          toast("Offline: inspection saved on this device and will sync when connection returns.");
        } catch(storageError) { toast(`Could not save inspection offline: ${storageError.message}`,true); }
      } else toast(error.message,true);
    }
  });
}
function modal(title,content) {
  const wrap=document.createElement("div"); wrap.className="modal-backdrop";
  wrap.innerHTML=`<section class="modal"><div class="panel-heading"><h2>${esc(title)}</h2><button type="button" class="icon-button" data-close-modal aria-label="Close">×</button></div>${content}</section>`;
  wrap.querySelector("[data-close-modal]").addEventListener("click",()=>wrap.remove());
  wrap.addEventListener("click",event=>{if(event.target===wrap)wrap.remove();});
  document.body.append(wrap); return wrap;
}

$("#loginForm").addEventListener("submit",async event=>{
  event.preventDefault(); const data=Object.fromEntries(new FormData(event.currentTarget));
  try{await signIn(data.email,data.password);}catch(error){toast(error.message,true);}
});
$("#registerForm").addEventListener("submit",async event=>{
  event.preventDefault();const form=event.currentTarget;const data=formDataObject(form);
  try{await request("/api/auth/register",{method:"POST",body:JSON.stringify(data)});toast("Account created. Sign in to continue.");form.reset();showAuth(false);}
  catch(error){toast(error.message,true);}
});
$("#showRegister").addEventListener("click",()=>showAuth(true));
$("#backToLogin").addEventListener("click",()=>showAuth(false));
$$("[data-demo]").forEach(button=>button.addEventListener("click",async()=>{
  try{await signIn(button.dataset.demo,"DriveEasy123!");}catch(error){toast(error.message,true);}
}));
$("#logout").addEventListener("click",()=>logout());
$("#navigation").addEventListener("click",event=>{const button=event.target.closest("[data-page]");if(button)openPage(button.dataset.page);});
$("#page").addEventListener("submit",async event=>{
  event.preventDefault();const form=event.target;
  try{
    if(form.id==="searchForm") await runSearch(form);
    if(form.id==="documentsForm"){await request("/api/documents",{method:"POST",body:new FormData(form)});toast("Documents uploaded securely.");openPage("documents");}
    if(form.id==="maintenanceForm"){const d=formDataObject(form);d.vehicleId=Number(d.vehicleId);d.dueKm=d.dueKm?Number(d.dueKm):null;await request("/api/maintenance",{method:"POST",body:JSON.stringify(d)});toast("Maintenance scheduled.");openPage("maintenance");}
    if(form.id==="feedbackForm"){const d=formDataObject(form);d.bookingId=Number(d.bookingId);d.rating=Number(d.rating);await request("/api/feedback",{method:"POST",body:JSON.stringify(d)});toast("Thanks for sharing your feedback.");openPage("help");}
    if(form.id==="complaintForm"){const d=formDataObject(form);if(d.bookingId)d.bookingId=Number(d.bookingId);await request("/api/complaints",{method:"POST",body:JSON.stringify(d)});toast("Your complaint was submitted.");openPage(state.user.role==="CUSTOMER"?"help":"complaints");}
    if(form.id==="categoryForm"){const d=formDataObject(form);d.category=d.category.toUpperCase();d.dailyMultiplier=Number(d.dailyMultiplier);d.dailyAddon=Number(d.dailyAddon);d.active=true;await request("/api/categories",{method:"POST",body:JSON.stringify(d)});toast("Vehicle category added.");openPage("fleet");}
    if(form.matches(".category-rate-form")){const d=formDataObject(form);d.category=form.dataset.category;d.dailyMultiplier=Number(d.dailyMultiplier);d.dailyAddon=Number(d.dailyAddon);d.active=d.active==="true";await request(`/api/categories/${encodeURIComponent(d.category)}`,{method:"PUT",body:JSON.stringify(d)});toast("Category and rental rate updated.");openPage("fleet");}
  }catch(error){toast(error.message,true);}
});
$("#page").addEventListener("change",event=>{
  if(event.target.id==="pickupAt"||event.target.id==="returnAt"){}
});
$("#page").addEventListener("click",async event=>{
  const button=event.target.closest("button,a");if(!button)return;
  try{
    if(button.matches("[data-book]")){
      const form=$("#searchForm");const dates=Object.fromEntries(new FormData(form));const branches=await request("/api/branches");
      const modalNode=modal("Reserve your car",`<p class="muted">Select your rental options. The security deposit is simulated for this prototype.</p>
        <form id="bookingModalForm" class="stack-form"><input type="hidden" name="vehicleId" value="${button.dataset.book}"><input type="hidden" name="pickupAt" value="${localToIso(dates.pickupAt)}"><input type="hidden" name="returnAt" value="${localToIso(dates.returnAt)}"><input type="hidden" name="pickupBranchId" value="${button.dataset.branch}">
        <label>Return branch<select name="returnBranchId">${branches.map(b=>`<option value="${b.id}" ${String(b.id)===String(button.dataset.branch)?"selected":""}>${esc(b.name)} — ${esc(b.city)}</option>`).join("")}</select></label>
        <label>Rental type<select name="driveType"><option value="SELF_DRIVE">Self-drive</option><option value="WITH_DRIVER">With driver (+ Rs. 3,000/day)</option></select></label>
        <label>Deposit payment method<select name="paymentMethod"><option>CARD</option><option>JAZZCASH</option><option>EASYPAISA</option><option>CASH</option></select></label>
        <button class="button button-dark full" type="submit">Confirm booking and pay deposit <span>→</span></button></form>`);
      $("#bookingModalForm",modalNode).addEventListener("submit",async e=>{e.preventDefault();const data=formDataObject(e.currentTarget);data.vehicleId=Number(data.vehicleId);data.pickupBranchId=Number(data.pickupBranchId);data.returnBranchId=Number(data.returnBranchId);try{const result=await request("/api/bookings",{method:"POST",body:JSON.stringify(data)});modalNode.remove();toast(`Booking #${result.id} created — ${pretty(result.status)}.`);openPage("rentals");}catch(error){toast(error.message,true);}});
    }
    if(button.matches("[data-agreement]")){await request(`/api/bookings/${button.dataset.agreement}/agreement`,{method:"POST"});toast("Agreement signed.");openPage("rentals");}
    if(button.matches("[data-change-dates]")){
      const m=modal("Change rental dates",`<form id="changeDatesForm" class="stack-form"><label>New pickup<input name="pickupAt" type="datetime-local" value="${apiDateToInput(button.dataset.bookingStart)}" required></label><label>New return<input name="returnAt" type="datetime-local" value="${apiDateToInput(button.dataset.bookingEnd)}" required></label><button class="button button-dark">Save new dates</button></form>`);
      $("#changeDatesForm",m).addEventListener("submit",async e=>{e.preventDefault();const d=formDataObject(e.currentTarget);d.pickupAt=localToIso(d.pickupAt);d.returnAt=localToIso(d.returnAt);try{await request(`/api/bookings/${button.dataset.changeDates}/dates`,{method:"PUT",body:JSON.stringify(d)});m.remove();toast("Rental dates updated.");openPage("rentals");}catch(error){toast(error.message,true);}});
    }
    if(button.matches("[data-cancel]")&&confirm("Cancel this booking? The simulated deposit will be refunded.")){await request(`/api/bookings/${button.dataset.cancel}/cancel`,{method:"POST"});toast("Booking cancelled.");openPage("rentals");}
    if(button.matches("[data-review]")){const approved=button.dataset.approve==="true";const reason=approved?null:prompt("Reason for rejection:");if(!approved&&!reason)return;await request(`/api/documents/${button.dataset.review}/review`,{method:"POST",body:JSON.stringify({approved,reason})});toast(`Documents ${approved?"approved":"rejected"}.`);openPage("verification");}
    if(button.matches("[data-pickup]"))inspectionEditor(button.dataset.pickup,false);
    if(button.matches("[data-return]"))inspectionEditor(button.dataset.return,true);
    if(button.matches("[data-assign]")){const b=(await request("/api/bookings/active")).find(row=>String(row.id)===button.dataset.assign);const drivers=await request(`/api/drivers/available?pickupAt=${encodeURIComponent(String(b.pickup_at).replace(" ","T"))}&returnAt=${encodeURIComponent(String(b.return_at).replace(" ","T"))}`);if(!drivers.length){toast("No drivers available for those dates.",true);return;}const selected=prompt("Enter the ID of an available driver:\n"+drivers.map(d=>`${d.id} — ${d.name} (${d.mobile})`).join("\n"),drivers[0].id);if(!selected)return;await request(`/api/bookings/${b.id}/driver`,{method:"POST",body:JSON.stringify({driverId:Number(selected)})});toast("Driver assigned.");openPage("operations");}
    if(button.matches("[data-complete-maintenance]")){const cost=Number(prompt("Final maintenance cost (Rs.):","0"));await request(`/api/maintenance/${button.dataset.completeMaintenance}/complete`,{method:"POST",body:JSON.stringify({cost})});toast("Maintenance marked complete.");openPage("maintenance");}
    if(button.matches("[data-disable-vehicle]")&&confirm("Disable this vehicle? It will disappear from search.")){await request(`/api/vehicles/${button.dataset.disableVehicle}`,{method:"DELETE"});toast("Vehicle disabled.");openPage("fleet");}
    if(button.matches("[data-user-active]")){await request(`/api/users/${button.dataset.userActive}/status`,{method:"PATCH",body:JSON.stringify({active:button.dataset.active==="true",blacklisted:button.dataset.blacklisted==="true"})});toast("Account status updated.");openPage("users");}
    if(button.matches("[data-blacklist]")){await request(`/api/users/${button.dataset.blacklist}/status`,{method:"PATCH",body:JSON.stringify({active:true,blacklisted:button.dataset.blacklisted==="true"})});toast("Customer access updated.");openPage("users");}
    if(button.matches("[data-customer-blacklist]")){await request(`/api/customers/${button.dataset.customerBlacklist}/blacklist`,{method:"PATCH",body:JSON.stringify({blacklisted:button.dataset.blacklisted==="true"})});toast("Customer blacklist status updated.");openPage("customers");}
    if(button.matches("[data-resolve]")){const resolution=prompt("Resolution summary:");if(!resolution)return;await request(`/api/complaints/${button.dataset.resolve}`,{method:"PATCH",body:JSON.stringify({resolution})});toast("Complaint resolved.");openPage("complaints");}
    if(button.matches("[data-trip-status]")){const selected=prompt("Enter next trip status: STARTED, CUSTOMER_PICKED, or COMPLETED","STARTED");if(!selected)return;await request(`/api/drivers/trips/${button.dataset.tripStatus}/status`,{method:"PUT",body:JSON.stringify({status:selected.toUpperCase().replaceAll(" ","_")})});toast("Trip status updated.");openPage("trips");}
    if(button.matches("#driverGpsButton"))startDriverGpsSharing(button);
    if(button.matches("[data-track-vehicle]")){state.selectedVehicleId=button.dataset.trackVehicle;await trackingPage();}
    if(button.matches("#addVehicle"))await vehicleEditor();
    if(button.matches("[data-edit-vehicle]"))await vehicleEditor(button.dataset.editVehicle);
    if(button.matches("#addUser"))await accountEditor();
    if(button.matches("#addBranch")){
      const m=modal("Add a rental branch",`<form id="addBranchForm" class="stack-form"><label>Branch name<input name="name" required></label><label>City<input name="city" required></label><label>Address<input name="address" required></label><button class="button button-dark">Create branch</button></form>`);
      $("#addBranchForm",m).addEventListener("submit",async e=>{e.preventDefault();try{await request("/api/branches",{method:"POST",body:JSON.stringify(formDataObject(e.currentTarget))});m.remove();toast("Branch created.");openPage("fleet");}catch(error){toast(error.message,true);}});
    }
    if(button.matches("[data-edit-branch]")){
      const m=modal("Edit branch details",`<form id="editBranchForm" class="stack-form"><label>Branch name<input name="name" value="${button.dataset.name}" required></label><label>City<input name="city" value="${button.dataset.city}" required></label><label>Address<input name="address" value="${button.dataset.address}" required></label><button class="button button-dark">Save branch</button></form>`);
      $("#editBranchForm",m).addEventListener("submit",async e=>{e.preventDefault();try{await request(`/api/branches/${button.dataset.editBranch}`,{method:"PUT",body:JSON.stringify(formDataObject(e.currentTarget))});m.remove();toast("Branch updated.");openPage("fleet");}catch(error){toast(error.message,true);}});
    }
    if(button.matches("[data-invoice]")){const b=(await request("/api/bookings/mine")).find(row=>String(row.id)===button.dataset.invoice);alert(`DriveEasy invoice #${b.invoice_id}\nRental: ${cash(b.rent_amount)}\nDriver: ${cash(b.driver_charge)}\nLate return: ${cash(b.late_charge)}\nFuel: ${cash(b.fuel_charge)}\nExtra mileage: ${cash(b.mileage_charge)}\nDamage: ${cash(b.damage_charge)}\nOther branch: ${cash(b.extra_branch_fee)}\nTotal: ${cash(b.total_amount)}\nDeposit: ${cash(b.deposit)}\nRefund: ${cash(b.refund_amount)}`);}
    if(button.matches("#exportReport")){
      const headers=state.auth?{Authorization:`Basic ${state.auth}`}:{};
      const response=await fetch("/api/reports/export",{headers});if(!response.ok)throw new Error("Report export failed.");
      const url=URL.createObjectURL(await response.blob());const link=document.createElement("a");link.href=url;link.download="driveeasy-branch-report.csv";link.click();URL.revokeObjectURL(url);
    }
    if(button.matches("[data-refresh]"))openPage(state.page);
  }catch(error){toast(error.message,true);}
});
$("#notificationButton").addEventListener("click",async()=>{
  try{const items=await request("/api/notifications");alert(items.length?items.slice(0,8).map(n=>`${dateText(n.created_at)}\n${n.message}`).join("\n\n"):"No notifications yet.");}
  catch(error){toast(error.message,true);}
});

if(state.auth){
  request("/api/auth/me").then(user=>{state.user=user;$("#auth").hidden=true;$("#app").hidden=false;buildNavigation();openPage("dashboard");syncOfflineInspections();})
    .catch(()=>logout(false));
} else showAuth(false);

window.addEventListener("online",syncOfflineInspections);
