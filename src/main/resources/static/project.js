// Attach Spring Security's CSRF token to same-origin modifying fetch requests.
// This also allows the original template's JSON travel-planner requests to work.
const nativeFetch = window.fetch.bind(window);
async function getCsrf() {
    const response = await nativeFetch('/project/csrf', {cache: 'no-store'});
    if (!response.ok) throw new Error('Could not establish a secure session. Reload the page.');
    return response.json();
}
window.fetch = async function(input, options = {}) {
    const url = new URL(input instanceof Request ? input.url : input, location.href);
    const method = (options.method || (input instanceof Request ? input.method : 'GET')).toUpperCase();
    if (url.origin === location.origin && !['GET','HEAD','OPTIONS','TRACE'].includes(method)) {
        const token = await getCsrf();
        const headers = new Headers(options.headers || (input instanceof Request ? input.headers : undefined));
        headers.set(token.headerName, token.token);
        options = {...options, headers};
    }
    return nativeFetch(input, options);
};
async function api(url, data) {
    const res = await fetch(url, data === undefined ? {} : {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(data)});
    if (res.redirected && new URL(res.url).pathname === '/login.html') { location.href='/login.html'; throw new Error('Sign in again.'); }
    if (!res.ok) {
        const messages = {400:'Check the form fields and try again.',403:'Session expired. Reload the page.',409:'That username is already taken.',502:'Could not generate a plan. Please try again.'};
        throw new Error(messages[res.status] || 'Request failed. Check cloud logs or try again.');
    }
    return res.json();
}
function status(message, error=false) { const el=document.querySelector('#status'); if(el){el.textContent=message;el.classList.toggle('error',error);} }
function formData(form) { return Object.fromEntries(new FormData(form)); }
async function secureForm(form) {
    const token=await getCsrf();
    const field=document.createElement('input'); field.type='hidden';field.name=token.parameterName;field.value=token.token;form.append(field);
    form.querySelector('button').disabled=false;
}
function bindAsync(form, handler) {
    form.addEventListener('submit', async event => {
        event.preventDefault(); const button=form.querySelector('button');button.disabled=true;
        try { await handler(formData(form)); } catch(e) {status(e.message,true);} finally {button.disabled=false;}
    });
}
function renderHistory(plans) {
    const list=document.querySelector('#history');list.replaceChildren();
    if(!plans.length){list.textContent='No saved plans yet. Generate your first one!';return;}
    for(const plan of plans){const item=document.createElement('details');const title=document.createElement('summary');title.textContent=`vs. ${plan.opponent} · ${plan.venue} · ${plan.created.slice(0,10)}`;const text=document.createElement('pre');text.textContent=plan.result;const meta=document.createElement('p');meta.className='meta';meta.textContent=`${plan.fans} fans · $${plan.budget} per fan`;item.append(title,meta,text);list.append(item);}
}
async function loadHistory(){renderHistory(await api('/project/plans'));}
document.addEventListener('DOMContentLoaded', async () => {
    try {
        for(const form of document.querySelectorAll('[data-secure-form]')) await secureForm(form);
        const login=document.querySelector('#login');
        if(login){const q=new URLSearchParams(location.search);if(q.has('error'))status('Incorrect username or password.',true);else if(q.has('logout'))status('You have signed out.');else if(q.has('registered'))status('Account created. Sign in below.');}
        const register=document.querySelector('#register');
        if(register)bindAsync(register,async data=>{await api('/project/register',data);location.href='/login.html?registered';});
        const profile=document.querySelector('#profile');
        if(profile){bindAsync(profile,async data=>{await api('/project/profile',data);status('Profile saved to Datastore.');});const data=await api('/project/profile');document.querySelector('#username').textContent=data.username;for(const key of ['firstName','lastName','email'])profile.elements[key].value=data[key];}
        const game=document.querySelector('#gameday');
        if(game){bindAsync(game,async data=>{status('Generating your game-day plan …');data.fans=Number(data.fans);data.budget=Number(data.budget);const plan=await api('/project/plans',data);document.querySelector('#result').textContent=plan.result;document.querySelector('#resultPanel').hidden=false;status('Game-day plan generated and saved.');await loadHistory();});await loadHistory();}
    } catch(e){status(e.message,true);}
});
