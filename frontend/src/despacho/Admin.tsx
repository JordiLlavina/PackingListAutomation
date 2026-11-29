// La administración (solo ADMIN, pestaña «Usuarios»), tres bloques apilados.
// «Usuarios»: la tabla con su rol, si está activo y su último acceso; por
// fila, cambiar el rol, desactivar o activar y cambiar la contraseña. Todos
// entran con usuario y contraseña; un usuario del taller de cuando se entraba
// con código sale marcado «sin contraseña» hasta que se le pone una. El correo
// de cada uno es con el que se le reconoce cuando reenvía algo al buzón de
// propuestas de la IA: solo cuenta en despacho y admin, y se puede quitar.
// «Dispositivos»: los móviles y tablets del taller, que se dan de alta solos
// al entrar, con su último uso y «Revocar», que lo saca de la app en ese
// aparato. «Claude en un PC»: los tokens con los que una sesión de Claude Code
// de la red local propone y consulta a nombre de un usuario (MCP); el token se
// enseña una sola vez, al crearlo, con el comando listo para pegar, porque en
// el servidor solo queda su huella. Si el servidor no tiene esa API, el bloque
// no sale. Cada acción vuelve a pedir las listas.
import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { ErrorApi } from '../comun/api';
import {
  ROLES,
  cambiarUsuario,
  crearUsuario,
  dispositivos as pedirDispositivos,
  estadoDispositivo,
  pareceCorreo,
  revocarDispositivo,
  usuarios as pedirUsuarios,
  type Dispositivo,
  type Rol,
  type Usuario,
} from '../comun/admin';
import { Icono } from '../comun/iconos';
import {
  comandoClaude,
  crearToken,
  estadoToken,
  revocarToken,
  tokens as pedirTokens,
  usuariosParaToken,
  type Token,
} from '../comun/propuestas';
import { useSesion } from '../comun/sesion';
import { hace } from '../comun/tiempo';
import { toast } from '../comun/toast';

const TEXTO_ROL: Record<Rol, string> = { TALLER: 'Taller', DESPACHO: 'Despacho', ADMIN: 'Admin' };

/** Lo que cabe de un nombre de navegador en la tabla; el entero va en el `title`. */
const LARGO_NOMBRE = 60;

function mensaje(e: unknown, porDefecto: string): string {
  return e instanceof ErrorApi ? e.message : porDefecto;
}

function recortar(texto: string): string {
  return texto.length > LARGO_NOMBRE ? `${texto.slice(0, LARGO_NOMBRE - 1)}…` : texto;
}

const NUEVO_VACIO = { nombre: '', login: '', password: '', rol: 'TALLER' as Rol, correo: '' };

/** El token recién creado, mientras su diálogo está abierto: después no se puede volver a ver. */
type TokenALaVista = { token: string; usuario: string; nombre: string };

/** Qué se acaba de copiar en el diálogo del token; «a-mano» si el navegador no ha dejado y se ha quedado seleccionado. */
type Copiado = 'token' | 'comando' | 'a-mano' | null;

export default function Admin() {
  const { sesion } = useSesion();
  const [listaUsuarios, setListaUsuarios] = useState<Usuario[] | null>(null);
  const [listaDispositivos, setListaDispositivos] = useState<Dispositivo[] | null>(null);
  const [errorUsuarios, setErrorUsuarios] = useState<string | null>(null);
  const [errorDispositivos, setErrorDispositivos] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState(false);

  const dialogoAlta = useRef<HTMLDialogElement>(null);
  const [nuevo, setNuevo] = useState(NUEVO_VACIO);
  const [errorAlta, setErrorAlta] = useState<string | null>(null);

  const dialogoPassword = useRef<HTMLDialogElement>(null);
  const [paraPassword, setParaPassword] = useState<Usuario | null>(null);
  const [password, setPassword] = useState('');
  const [errorPassword, setErrorPassword] = useState<string | null>(null);

  const dialogoCorreo = useRef<HTMLDialogElement>(null);
  const [paraCorreo, setParaCorreo] = useState<Usuario | null>(null);
  const [correo, setCorreo] = useState('');
  const [errorCorreo, setErrorCorreo] = useState<string | null>(null);

  const dialogoRevocar = useRef<HTMLDialogElement>(null);
  const [aRevocar, setARevocar] = useState<Dispositivo | null>(null);

  // Los tokens de Claude: null mientras no se sabe o si el servidor no los da (entonces su bloque no se pinta).
  const [listaTokens, setListaTokens] = useState<Token[] | null>(null);
  const dialogoToken = useRef<HTMLDialogElement>(null);
  const [nuevoToken, setNuevoToken] = useState({ usuarioId: '', nombre: '' });
  const [errorToken, setErrorToken] = useState<string | null>(null);
  const dialogoTokenCreado = useRef<HTMLDialogElement>(null);
  const [tokenALaVista, setTokenALaVista] = useState<TokenALaVista | null>(null);
  const [copiado, setCopiado] = useState<Copiado>(null);
  const campoToken = useRef<HTMLInputElement>(null);
  const campoComando = useRef<HTMLTextAreaElement>(null);
  const dialogoRevocarToken = useRef<HTMLDialogElement>(null);
  const [tokenARevocar, setTokenARevocar] = useState<Token | null>(null);

  const cargar = useCallback(async () => {
    await Promise.all([
      pedirUsuarios()
        .then((u) => {
          setListaUsuarios(u);
          setErrorUsuarios(null);
        })
        .catch((e: unknown) => setErrorUsuarios(mensaje(e, 'No se han podido cargar los usuarios'))),
      pedirDispositivos()
        .then((d) => {
          setListaDispositivos(d);
          setErrorDispositivos(null);
        })
        .catch((e: unknown) => setErrorDispositivos(mensaje(e, 'No se han podido cargar los dispositivos'))),
      // Un servidor sin esta API (o un fallo): el bloque de Claude no sale, sin error en pantalla.
      pedirTokens()
        .then((lista) => setListaTokens(lista ?? []))
        .catch(() => setListaTokens(null)),
    ]);
  }, []);

  useEffect(() => {
    void cargar();
  }, [cargar]);

  const cambiar = async (u: Usuario, cambios: Parameters<typeof cambiarUsuario>[1], hecho: string) => {
    setOcupado(true);
    try {
      await cambiarUsuario(u.id, cambios);
      toast(hecho);
      await cargar();
    } catch (e) {
      toast(mensaje(e, 'No se ha podido guardar el cambio'));
    } finally {
      setOcupado(false);
    }
  };

  const abrirAlta = () => {
    setNuevo(NUEVO_VACIO);
    setErrorAlta(null);
    dialogoAlta.current?.showModal();
  };

  const darDeAlta = async (e: FormEvent) => {
    e.preventDefault();
    setOcupado(true);
    setErrorAlta(null);
    try {
      await crearUsuario({ ...nuevo, nombre: nuevo.nombre.trim(), login: nuevo.login.trim(), correo: nuevo.correo.trim() });
      dialogoAlta.current?.close();
      toast(`${nuevo.nombre.trim()} dado de alta`);
      await cargar();
    } catch (err) {
      setErrorAlta(mensaje(err, 'No se ha podido dar de alta el usuario'));
    } finally {
      setOcupado(false);
    }
  };

  const abrirPassword = (u: Usuario) => {
    setParaPassword(u);
    setPassword('');
    setErrorPassword(null);
    dialogoPassword.current?.showModal();
  };

  const guardarPassword = async (e: FormEvent) => {
    e.preventDefault();
    if (!paraPassword) return;
    setOcupado(true);
    setErrorPassword(null);
    try {
      await cambiarUsuario(paraPassword.id, { password });
      dialogoPassword.current?.close();
      toast('Contraseña cambiada');
      await cargar();
    } catch (err) {
      setErrorPassword(mensaje(err, 'No se ha podido cambiar la contraseña'));
    } finally {
      setOcupado(false);
    }
  };

  const abrirCorreo = (u: Usuario) => {
    setParaCorreo(u);
    setCorreo(u.correo ?? '');
    setErrorCorreo(null);
    dialogoCorreo.current?.showModal();
  };

  // Vacío lo quita: es el único dato de un usuario que se puede borrar.
  const guardarCorreo = async (e: FormEvent) => {
    e.preventDefault();
    if (!paraCorreo) return;
    setOcupado(true);
    setErrorCorreo(null);
    try {
      await cambiarUsuario(paraCorreo.id, { correo: correo.trim() });
      dialogoCorreo.current?.close();
      toast(correo.trim() ? `Correo de ${paraCorreo.nombre} guardado` : `${paraCorreo.nombre} ya no tiene correo`);
      await cargar();
    } catch (err) {
      setErrorCorreo(mensaje(err, 'No se ha podido guardar el correo'));
    } finally {
      setOcupado(false);
    }
  };

  const abrirRevocar = (d: Dispositivo) => {
    setARevocar(d);
    dialogoRevocar.current?.showModal();
  };

  const revocar = async () => {
    if (!aRevocar) return;
    setOcupado(true);
    try {
      await revocarDispositivo(aRevocar.id);
      dialogoRevocar.current?.close();
      toast('Dispositivo revocado');
      await cargar();
    } catch (err) {
      dialogoRevocar.current?.close();
      toast(mensaje(err, 'No se ha podido revocar el dispositivo'));
    } finally {
      setOcupado(false);
    }
  };

  const conToken = usuariosParaToken(listaUsuarios ?? []);

  const abrirToken = () => {
    // De partida, quien está creando el token: lo normal es que sea para su propio PC.
    const yo = conToken.find((u) => u.id === sesion?.id) ?? conToken[0];
    setNuevoToken({ usuarioId: yo ? String(yo.id) : '', nombre: '' });
    setErrorToken(null);
    dialogoToken.current?.showModal();
  };

  const generarToken = async (e: FormEvent) => {
    e.preventDefault();
    const usuario = conToken.find((u) => String(u.id) === nuevoToken.usuarioId);
    const nombre = nuevoToken.nombre.trim();
    if (!usuario || !nombre) return;
    setOcupado(true);
    setErrorToken(null);
    try {
      const creado = await crearToken(usuario.id, nombre);
      dialogoToken.current?.close();
      setCopiado(null);
      setTokenALaVista({ token: creado.token, usuario: usuario.nombre, nombre });
      dialogoTokenCreado.current?.showModal();
      await cargar();
    } catch (err) {
      setErrorToken(mensaje(err, 'No se ha podido crear el token'));
    } finally {
      setOcupado(false);
    }
  };

  // Copiar solo funciona en https o en localhost; desde otro PC de la red por http, el texto se deja seleccionado para Ctrl+C.
  const copiar = async (que: 'token' | 'comando', texto: string) => {
    try {
      await navigator.clipboard.writeText(texto);
      setCopiado(que);
    } catch {
      const campo = que === 'token' ? campoToken.current : campoComando.current;
      campo?.focus();
      campo?.select();
      setCopiado('a-mano');
    }
  };

  const abrirRevocarToken = (t: Token) => {
    setTokenARevocar(t);
    dialogoRevocarToken.current?.showModal();
  };

  const revocarElToken = async () => {
    if (!tokenARevocar) return;
    setOcupado(true);
    try {
      await revocarToken(tokenARevocar.id);
      dialogoRevocarToken.current?.close();
      toast('Token revocado');
      await cargar();
    } catch (err) {
      dialogoRevocarToken.current?.close();
      toast(mensaje(err, 'No se ha podido revocar el token'));
    } finally {
      setOcupado(false);
    }
  };

  const comando = tokenALaVista ? comandoClaude(window.location.origin, tokenALaVista.token) : '';

  return (
    <div className="admin">
      <section aria-labelledby="titulo-usuarios">
        <div className="fila-titulo">
          <h2 id="titulo-usuarios">Usuarios</h2>
          <button className="boton marca" type="button" onClick={abrirAlta}>
            <Icono nombre="mas" /> Dar de alta un usuario
          </button>
        </div>
        {errorUsuarios ? (
          <p className="error">{errorUsuarios}</p>
        ) : !listaUsuarios ? (
          <p className="ayuda">Cargando…</p>
        ) : (
          <div className="marco-tabla">
            <table className="tabla-admin">
              <thead>
                <tr>
                  <th scope="col">Nombre</th>
                  <th scope="col">Login</th>
                  <th scope="col">Correo</th>
                  <th scope="col">Rol</th>
                  <th scope="col">Activo</th>
                  <th scope="col">Último acceso</th>
                  <th scope="col">
                    <span className="solo-lector">Acciones</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {listaUsuarios.map((u) => {
                  const soyYo = u.id === sesion?.id;
                  return (
                    <tr key={u.id} className={u.activo ? undefined : 'apagado'}>
                      <td>
                        <b>{u.nombre}</b>
                      </td>
                      <td>
                        {u.login}
                        {!u.conPassword && (
                          <span className="sin-password" title="No puede entrar hasta que se le ponga una contraseña">
                            sin contraseña
                          </span>
                        )}
                      </td>
                      <td>
                        <button
                          className="boton"
                          type="button"
                          disabled={ocupado}
                          title="Con este correo se le reconoce cuando reenvía algo al buzón de propuestas de la IA"
                          onClick={() => abrirCorreo(u)}
                        >
                          {u.correo ?? 'Poner correo'}
                        </button>
                      </td>
                      <td>
                        <select
                          aria-label={`Rol de ${u.nombre}`}
                          value={u.rol}
                          disabled={ocupado || soyYo}
                          title={soyYo ? 'No puedes cambiarte el rol a ti mismo' : undefined}
                          onChange={(e) => void cambiar(u, { rol: e.target.value as Rol }, `${u.nombre} pasa a ${TEXTO_ROL[e.target.value as Rol]}`)}
                        >
                          {ROLES.map((r) => (
                            <option key={r} value={r}>
                              {TEXTO_ROL[r]}
                            </option>
                          ))}
                        </select>
                      </td>
                      <td>{u.activo ? 'sí' : 'no'}</td>
                      <td>{u.ultimoAcceso ? hace(u.ultimoAcceso) : 'nunca'}</td>
                      <td>
                        <div className="acciones-fila">
                          <button
                            className="boton"
                            type="button"
                            disabled={ocupado || (soyYo && u.activo)}
                            title={soyYo && u.activo ? 'No puedes desactivarte a ti mismo' : undefined}
                            onClick={() => void cambiar(u, { activo: !u.activo }, u.activo ? `${u.nombre} desactivado` : `${u.nombre} activado`)}
                          >
                            {u.activo ? 'Desactivar' : 'Activar'}
                          </button>
                          <button className={u.conPassword ? 'boton' : 'boton marca'} type="button" disabled={ocupado} onClick={() => abrirPassword(u)}>
                            {u.conPassword ? 'Cambiar contraseña' : 'Poner contraseña'}
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section aria-labelledby="titulo-dispositivos">
        <div className="fila-titulo">
          <h2 id="titulo-dispositivos">Dispositivos</h2>
        </div>
        {errorDispositivos ? (
          <p className="error">{errorDispositivos}</p>
        ) : !listaDispositivos ? (
          <p className="ayuda">Cargando…</p>
        ) : listaDispositivos.length === 0 ? (
          <p className="ayuda">Todavía no ha entrado nadie del taller</p>
        ) : (
          <div className="marco-tabla">
            <table className="tabla-admin">
              <thead>
                <tr>
                  <th scope="col">Usuario</th>
                  <th scope="col">Navegador</th>
                  <th scope="col">Alta</th>
                  <th scope="col">Último uso</th>
                  <th scope="col">Estado</th>
                  <th scope="col">
                    <span className="solo-lector">Acciones</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {listaDispositivos.map((d) => {
                  const estado = estadoDispositivo(d);
                  const nombre = d.nombre ?? '';
                  return (
                    <tr key={d.id} className={d.revocado ? 'apagado' : undefined}>
                      <td>
                        <b>{d.usuario ?? `Usuario ${d.usuarioId}`}</b>
                      </td>
                      <td title={nombre.length > LARGO_NOMBRE ? nombre : undefined}>{recortar(nombre) || '—'}</td>
                      <td>{hace(d.alta)}</td>
                      <td>{d.ultimoUso ? hace(d.ultimoUso) : 'sin usar'}</td>
                      <td>
                        <span className="estado-dispositivo" data-estado={estado}>
                          {estado}
                        </span>
                      </td>
                      <td>
                        {!d.revocado && (
                          <div className="acciones-fila">
                            <button className="boton peligro" type="button" disabled={ocupado} onClick={() => abrirRevocar(d)}>
                              Revocar
                            </button>
                          </div>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {listaTokens !== null && (
        <section aria-labelledby="titulo-tokens">
          <div className="fila-titulo">
            <h2 id="titulo-tokens">Claude en un PC</h2>
            <button
              className="boton marca"
              type="button"
              disabled={conToken.length === 0}
              title={conToken.length === 0 ? 'Hace falta un usuario activo de despacho o admin' : undefined}
              onClick={abrirToken}
            >
              <Icono nombre="mas" /> Nuevo token
            </button>
          </div>
          <p className="ayuda">
            Con un token, el Claude Code de ese PC busca modelos y pieles y deja propuestas a nombre de su usuario. Solo desde la red local.
          </p>
          {listaTokens.length === 0 ? (
            <p className="ayuda">Todavía no hay ningún PC conectado</p>
          ) : (
            <div className="marco-tabla">
              <table className="tabla-admin">
                <thead>
                  <tr>
                    <th scope="col">Usuario</th>
                    <th scope="col">Nombre del PC</th>
                    <th scope="col">Creado</th>
                    <th scope="col">Último uso</th>
                    <th scope="col">Estado</th>
                    <th scope="col">
                      <span className="solo-lector">Acciones</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {listaTokens.map((t) => {
                    const estado = estadoToken(t);
                    const nombre = t.nombre ?? '';
                    return (
                      <tr key={t.id} className={t.revocado ? 'apagado' : undefined}>
                        <td>
                          <b>{t.usuario ?? `Usuario ${t.usuarioId}`}</b>
                        </td>
                        <td title={nombre.length > LARGO_NOMBRE ? nombre : undefined}>{recortar(nombre) || '—'}</td>
                        <td>{hace(t.creado)}</td>
                        <td>{t.ultimoUso ? hace(t.ultimoUso) : 'sin usar'}</td>
                        <td>
                          <span className="estado-dispositivo" data-estado={estado}>
                            {estado}
                          </span>
                        </td>
                        <td>
                          {!t.revocado && (
                            <div className="acciones-fila">
                              <button className="boton peligro" type="button" disabled={ocupado} onClick={() => abrirRevocarToken(t)}>
                                Revocar
                              </button>
                            </div>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      <dialog ref={dialogoToken} className="dialogo" aria-labelledby="titulo-token">
        <form onSubmit={(e) => void generarToken(e)}>
          <h2 id="titulo-token">Nuevo token de Claude</h2>
          <label className="campo">
            Usuario
            <select value={nuevoToken.usuarioId} onChange={(e) => setNuevoToken({ ...nuevoToken, usuarioId: e.target.value })}>
              {conToken.map((u) => (
                <option key={u.id} value={String(u.id)}>
                  {u.nombre} ({TEXTO_ROL[u.rol]})
                </option>
              ))}
            </select>
          </label>
          <p className="ayuda">Lo que Claude proponga o acepte desde ese PC quedará a su nombre.</p>
          <label className="campo">
            Nombre del PC
            <input
              value={nuevoToken.nombre}
              maxLength={120}
              autoComplete="off"
              placeholder="PC de Marta"
              onChange={(e) => setNuevoToken({ ...nuevoToken, nombre: e.target.value })}
            />
          </label>
          {errorToken && <p className="error">{errorToken}</p>}
          <div className="botones">
            <button className="boton ok" type="submit" disabled={ocupado || !nuevoToken.usuarioId || !nuevoToken.nombre.trim()}>
              Crear el token
            </button>
            <button className="boton" type="button" onClick={() => dialogoToken.current?.close()}>
              Cancelar
            </button>
          </div>
        </form>
      </dialog>

      {/* Sin cerrar con Esc: el token no se vuelve a ver, así que se sale con el botón, a sabiendas. */}
      <dialog
        ref={dialogoTokenCreado}
        className="dialogo token-creado"
        aria-labelledby="titulo-token-creado"
        onCancel={(e) => e.preventDefault()}
        onClose={() => setTokenALaVista(null)}
      >
        <div className="formulario">
          <h2 id="titulo-token-creado">
            Token de {tokenALaVista?.usuario} para «{tokenALaVista?.nombre}»
          </h2>
          <p className="aviso-fijo" role="alert">
            <b>Cópialo ahora: no se volverá a ver.</b> Aquí solo queda su huella; si se pierde, se revoca y se crea otro.
          </p>
          <label className="campo">
            Token
            <input ref={campoToken} className="copiable" readOnly value={tokenALaVista?.token ?? ''} onFocus={(e) => e.currentTarget.select()} />
          </label>
          <label className="campo">
            Comando para conectar Claude Code (se pega en la terminal de ese PC)
            <textarea ref={campoComando} className="copiable" readOnly rows={4} value={comando} onFocus={(e) => e.currentTarget.select()} />
          </label>
          <p className="ayuda" role="status">
            {copiado === 'comando' && 'Comando copiado.'}
            {copiado === 'token' && 'Token copiado.'}
            {copiado === 'a-mano' && 'Este navegador no deja copiar solo: está seleccionado, cópialo con Ctrl+C.'}
          </p>
          <div className="botones">
            <button className="boton marca" type="button" onClick={() => void copiar('comando', comando)}>
              Copiar el comando
            </button>
            <button className="boton" type="button" onClick={() => void copiar('token', tokenALaVista?.token ?? '')}>
              Copiar solo el token
            </button>
            <button
              className="boton"
              type="button"
              onClick={() => {
                dialogoTokenCreado.current?.close();
                // Se olvida ya, sin esperar al evento de cierre: el token no debe quedarse en la página.
                setTokenALaVista(null);
              }}
            >
              Ya lo he copiado
            </button>
          </div>
        </div>
      </dialog>

      <dialog ref={dialogoRevocarToken} className="dialogo" aria-labelledby="titulo-revocar-token">
        <div className="formulario">
          <h2 id="titulo-revocar-token">
            Revocar el token de {tokenARevocar?.usuario ?? 'este usuario'}
            {tokenARevocar?.nombre ? ` («${tokenARevocar.nombre}»)` : ''}
          </h2>
          <p>El Claude de ese PC deja de poder entrar en la petición siguiente. Para volver a conectarlo hay que crear otro token. ¿Revocar?</p>
          <div className="botones">
            <button className="boton peligro" type="button" disabled={ocupado} onClick={() => void revocarElToken()}>
              Revocar
            </button>
            <button className="boton" type="button" onClick={() => dialogoRevocarToken.current?.close()}>
              Cancelar
            </button>
          </div>
        </div>
      </dialog>

      <dialog ref={dialogoAlta} className="dialogo" aria-labelledby="titulo-alta">
        <form onSubmit={(e) => void darDeAlta(e)}>
          <h2 id="titulo-alta">Dar de alta un usuario</h2>
          <label className="campo">
            Nombre
            <input value={nuevo.nombre} maxLength={120} autoFocus onChange={(e) => setNuevo({ ...nuevo, nombre: e.target.value })} />
          </label>
          <label className="campo">
            Login
            <input value={nuevo.login} maxLength={80} autoComplete="off" onChange={(e) => setNuevo({ ...nuevo, login: e.target.value })} />
          </label>
          <label className="campo">
            Contraseña
            <input
              type="password"
              value={nuevo.password}
              autoComplete="new-password"
              onChange={(e) => setNuevo({ ...nuevo, password: e.target.value })}
            />
          </label>
          {nuevo.rol === 'TALLER' && (
            <p className="ayuda">Con ella entra en la tablet y en su móvil; cada aparato se queda dentro y sale abajo, en «Dispositivos».</p>
          )}
          <label className="campo">
            Rol
            <select value={nuevo.rol} onChange={(e) => setNuevo({ ...nuevo, rol: e.target.value as Rol })}>
              {ROLES.map((r) => (
                <option key={r} value={r}>
                  {TEXTO_ROL[r]}
                </option>
              ))}
            </select>
          </label>
          <label className="campo">
            Correo (opcional)
            <input
              type="email"
              value={nuevo.correo}
              maxLength={200}
              autoComplete="off"
              onChange={(e) => setNuevo({ ...nuevo, correo: e.target.value })}
            />
          </label>
          {nuevo.rol !== 'TALLER' && (
            <p className="ayuda">Con este correo podrá reenviar fichas y documentos al buzón de propuestas de la IA.</p>
          )}
          {errorAlta && <p className="error">{errorAlta}</p>}
          <div className="botones">
            <button
              className="boton ok"
              type="submit"
              disabled={
                ocupado ||
                !nuevo.nombre.trim() ||
                !nuevo.login.trim() ||
                !nuevo.password.trim() ||
                (nuevo.correo.trim() !== '' && !pareceCorreo(nuevo.correo))
              }
            >
              Dar de alta
            </button>
            <button className="boton" type="button" onClick={() => dialogoAlta.current?.close()}>
              Cancelar
            </button>
          </div>
        </form>
      </dialog>

      <dialog ref={dialogoPassword} className="dialogo" aria-labelledby="titulo-password">
        <form onSubmit={(e) => void guardarPassword(e)}>
          <h2 id="titulo-password">{paraPassword?.conPassword ? 'Cambiar' : 'Poner'} la contraseña de {paraPassword?.nombre}</h2>
          <label className="campo">
            Contraseña nueva
            <input type="password" value={password} autoComplete="new-password" autoFocus onChange={(e) => setPassword(e.target.value)} />
          </label>
          {errorPassword && <p className="error">{errorPassword}</p>}
          <div className="botones">
            <button className="boton ok" type="submit" disabled={ocupado || !password.trim()}>
              Cambiar contraseña
            </button>
            <button className="boton" type="button" onClick={() => dialogoPassword.current?.close()}>
              Cancelar
            </button>
          </div>
        </form>
      </dialog>

      <dialog ref={dialogoCorreo} className="dialogo" aria-labelledby="titulo-correo">
        <form onSubmit={(e) => void guardarCorreo(e)}>
          <h2 id="titulo-correo">Correo de {paraCorreo?.nombre}</h2>
          <p className="ayuda">
            Es con el que se le reconoce cuando reenvía algo al buzón de propuestas de la IA. Solo cuenta si es de despacho o admin y está activo.
            Déjalo vacío para quitárselo.
          </p>
          <label className="campo">
            Correo
            <input type="email" value={correo} maxLength={200} autoComplete="off" autoFocus onChange={(e) => setCorreo(e.target.value)} />
          </label>
          {errorCorreo && <p className="error">{errorCorreo}</p>}
          <div className="botones">
            <button className="boton ok" type="submit" disabled={ocupado || (correo.trim() !== '' && !pareceCorreo(correo))}>
              {correo.trim() ? 'Guardar correo' : 'Quitar el correo'}
            </button>
            <button className="boton" type="button" onClick={() => dialogoCorreo.current?.close()}>
              Cancelar
            </button>
          </div>
        </form>
      </dialog>

      <dialog ref={dialogoRevocar} className="dialogo" aria-labelledby="titulo-revocar">
        <div className="formulario">
          <h2 id="titulo-revocar">Revocar el dispositivo de {aRevocar?.usuario ?? 'este usuario'}</h2>
          <p>Ese aparato sale de la app y, para volver a usarlo, tendrá que entrar con su contraseña. ¿Revocar?</p>
          <div className="botones">
            <button className="boton peligro" type="button" disabled={ocupado} onClick={() => void revocar()}>
              Revocar
            </button>
            <button className="boton" type="button" onClick={() => dialogoRevocar.current?.close()}>
              Cancelar
            </button>
          </div>
        </div>
      </dialog>
    </div>
  );
}
