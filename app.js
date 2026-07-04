const video = document.getElementById('video');
const playlistUI = document.getElementById('playlist');
const searchInput = document.getElementById('search');
const serverInput = document.getElementById('xc-server');
const userInput = document.getElementById('xc-user');
const passInput = document.getElementById('xc-pass');
const btnConectar = document.getElementById('btn-conectar');
let canales = [];

document.addEventListener('DOMContentLoaded', () => {
    const loginGuardado = localStorage.getItem('xc_login_data');
    if (loginGuardado) {
        const datos = JSON.parse(loginGuardado);
        serverInput.value = datos.server;
        userInput.value = datos.user;
        passInput.value = datos.pass;
        conectarXtream(datos.server, datos.user, datos.pass);
    }
});

btnConectar.addEventListener('click', () => {
    const server = serverInput.value.trim();
    const user = userInput.value.trim();
    const pass = passInput.value.trim();
    if (server && user && pass) {
        localStorage.setItem('xc_login_data', JSON.stringify({ server, user, pass }));
        conectarXtream(server, user, pass);
    } else {
        alert("Completa todos los campos.");
    }
});

async function conectarXtream(server, user, pass) {
    playlistUI.innerHTML = ""; 
    playlistUI.appendChild(crearElementoEspera());
    try {
        let urlBase = server.replace(/\/$/, "");
        if (urlBase.startsWith("https://")) urlBase = urlBase.replace("https://", "http://");
        if (!urlBase.startsWith("http://")) urlBase = "http://" + urlBase;
        
        const urlApi = `${urlBase}/player_api.php?username=${user}&password=${pass}&action=get_live_streams`;
        const urlConProxy = `https://corsproxy.io/?${encodeURIComponent(urlApi)}`;

        const respuesta = await fetch(urlConProxy);
        if (!respuesta.ok) throw new Error("Error de conexión.");
        const datosJson = await respuesta.json();

        if (Array.isArray(datosJson)) {
            canales = datosJson.map(item => ({
                nombre: item.name,
                id: item.stream_id,
                url: `${urlBase}/live/${user}/${pass}/${item.stream_id}.ts`
            }));
            renderizarLista(canales);
        } else {
            mostrarError("Credenciales incorrectas o cuenta vencida.");
        }
    } catch (error) {
        mostrarError("Error al conectar con el servidor IPTV.");
        console.error(error);
    }
}

function crearElementoEspera() {
    const div = document.createElement('div');
    div.className = "status-container";
    div.innerHTML = `<div class="spinner" style="display:block; margin: 0 auto 10px auto;"></div><div>Conectando con VICRO SYSTEM...</div>`;
    return div;
}

function mostrarError(msg) {
    playlistUI.innerHTML = `<div class="status-container" style="color:#ff4d6d;">⚠️<br>${msg}</div>`;
}

function renderizarLista(lista) {
    playlistUI.innerHTML = "";
    if (lista.length === 0) {
        playlistUI.innerHTML = '<div class="status-container">No hay canales libres.</div>';
        return;
    }
    lista.forEach(canal => {
        const li = document.createElement('li');
        li.textContent = canal.nombre;
        li.addEventListener('click', () => {
            document.querySelectorAll('#playlist li').forEach(el => el.classList.remove('active'));
            li.classList.add('active');
            reproducirCanal(canal.url);
        });
        playlistUI.appendChild(li);
    });
}

function reproducirCanal(url) {
    if (Hls.isSupported()) {
        const hls = new Hls();
        hls.loadSource(url);
        hls.attachMedia(video);
        hls.on(Hls.Events.MANIFEST_PARSED, () => video.play().catch(e => {}));
    } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
        video.src = url;
        video.addEventListener('loadedmetadata', () => video.play());
    } else {
        video.src = url;
        video.play().catch(e => alert("Navegador no compatible con transmisiones .ts"));
    }
}

searchInput.addEventListener('input', (e) => {
    const busqueda = e.target.value.toLowerCase();
    const filtrados = canales.filter(c => c.nombre.toLowerCase().includes(busqueda));
    renderizarLista(filtrados);
});
