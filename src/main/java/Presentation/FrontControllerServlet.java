package Presentation;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.ApplicationContext;

import Utils.*;
import annotation.Auth;
import annotation.WebAPI;

import java.lang.reflect.*;

@MultipartConfig(fileSizeThreshold = 1024 * 1024 * 2, maxFileSize = 1024 * 1024 * 10, maxRequestSize = 1024 * 1024 * 50)
public class FrontControllerServlet extends HttpServlet {

    private Map<UrlMethod, Mapping> mappingUrls;
    private String prefix;
    private String suffix;
    private Object springContext;
    private String authSessionKey;
    private String loginPage;
    private String roleSession;
    Utilitaire utilitaire = new Utilitaire();

    @SuppressWarnings("unchecked")
    @Override
    public void init() throws ServletException {
        this.mappingUrls = (Map<UrlMethod, Mapping>) getServletContext().getAttribute("mappingUrls");
        this.springContext = getServletContext().getAttribute("springContext");
        if (this.mappingUrls == null) {
            throw new ServletException(
                    "Le mapping des URL n'a pas été initialisé. Assurez-vous que le RequestControllerListener est correctement configuré.");
        }
        this.prefix = getServletContext().getInitParameter("viewPrefix");
        this.suffix = getServletContext().getInitParameter("viewSuffix");
        this.authSessionKey = getInitParameter("authSessionKey");
        this.loginPage = getInitParameter("loginPage");
        this.roleSession = getInitParameter("roleSession");
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        processRequest(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        processRequest(request, response);
    }

    protected void processRequest(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        String path = request.getPathInfo();
        if (path == null || path.equals("/")) {
            path = request.getServletPath();
        }
        // Laisser Tomcat servir les ressources statiques (CSS, JS, images, fonts)
        if (path != null && (path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/images/")
                || path.endsWith(".css") || path.endsWith(".js") || path.endsWith(".png")
                || path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".gif")
                || path.endsWith(".svg") || path.endsWith(".ico"))) {
            RequestDispatcher defaultDispatcher = getServletContext().getNamedDispatcher("default");
            if (defaultDispatcher != null) {
                defaultDispatcher.forward(request, response);
                return;
            }
        }

        HttpMethod requestMethod = HttpMethod.valueOf(request.getMethod().toUpperCase());
        UrlMethod urlMethod = new UrlMethod(path, requestMethod);

        if (this.mappingUrls.containsKey(urlMethod)) {
            Mapping cible = this.mappingUrls.get(urlMethod);

            System.out.println("<h3>Route trouvée !</h3>");
            System.out.println("URL  : " + urlMethod.getUrl() + ",methode " + urlMethod.getMethod() + "<br>");
            System.out.println("Classe : " + cible.getControllerInstance().getName() + "<br>");
            System.out.println("Méthode associée : " + cible.getMethode().getName() + "()<br>");

            try {
                Class<?> classeDuControleur = cible.getControllerInstance();
                Map<Class<?>, Object> controlleurSingleton = (Map<Class<?>, Object>) getServletContext()
                        .getAttribute("controlleurSingleton");

                Object instanceControleur = controlleurSingleton.get(classeDuControleur);
                if (instanceControleur == null) {
                    instanceControleur = classeDuControleur.getDeclaredConstructor().newInstance();
                    controlleurSingleton.put(classeDuControleur, instanceControleur);
                    System.out.println("[NOUVELLE INSTANCE] pour : " + classeDuControleur.getName());
                } else {
                    System.out.println("[RÉUTILISATION DE L' INSTANCE] de : " + classeDuControleur.getName());
                }

                Method methodeAExecuter = cible.getMethode();

                Map<String, Session> session = (Map<String, Session>) getServletContext().getAttribute("session");

                Parameter[] parametres = methodeAExecuter.getParameters();
                Object[] arguments = new Object[parametres.length];

                for (int i = 0; i < parametres.length; i++) {
                    Parameter param = parametres[i];
                    String nomParam = param.getName();

                    if (param.getType() == ApplicationContext.class) {
                        arguments[i] = springContext;
                    } else if (param.getType() == Session.class) {

                        HttpSession httpSession = request.getSession(true);
                        String idSession = httpSession.getId();
                        Session mysession;
                        if (session.containsKey(idSession)) {
                            mysession = session.get(idSession);
                        } else {
                            mysession = new Session(httpSession);
                            session.put(idSession, mysession);
                        }
                        arguments[i] = mysession;
                    } else if (param.getType() == String.class || param.getType() == Integer.class
                            || param.getType() == int.class || param.getType() == double.class
                            || param.getType() == Double.class || param.getType() == Boolean.class
                            || param.getType() == boolean.class || param.getType() == java.sql.Date.class
                            || param.getType() == java.util.Date.class || param.getType() == java.time.LocalDate.class) {
                        arguments[i] = utilitaire.ConvertType(request.getParameter(nomParam), param.getType());
                    } else if (List.class.isAssignableFrom(param.getType())) {

                        Type genericType = param.getParameterizedType();
                        Class<?> itemClass = Object.class;
                        if (genericType instanceof ParameterizedType) {
                            ParameterizedType pt = (ParameterizedType) genericType;
                            itemClass = (Class<?>) pt.getActualTypeArguments()[0];
                        }
                        String prefixeParam = param.getName().toLowerCase();
                        String prefixeClasse = itemClass.getSimpleName().toLowerCase();

                        java.util.Set<Integer> indices = new java.util.TreeSet<>();
                        for (String key : request.getParameterMap().keySet()) {
                            String lowerKey = key.toLowerCase();

                            if ((lowerKey.startsWith(prefixeParam + "[") || lowerKey.startsWith(prefixeClasse + "["))
                                    && lowerKey.contains("]")) {
                                try {
                                    int start = lowerKey.indexOf('[') + 1;
                                    int end = lowerKey.indexOf(']');
                                    int index = Integer.parseInt(lowerKey.substring(start, end));
                                    indices.add(index);
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                        List<Object> listeObjets = new ArrayList<>();
                        for (int index : indices) {
                                    if (itemClass == String.class || itemClass == Integer.class
                                            || itemClass == int.class || itemClass == double.class
                                            || itemClass == Double.class || itemClass == Boolean.class
                                            || itemClass == boolean.class || itemClass == java.sql.Date.class
                                            || itemClass == java.util.Date.class || itemClass == java.time.LocalDate.class) {

                                String cle1 = prefixeParam + "[" + index + "]";
                                String cle2 = prefixeClasse + "[" + index + "]";

                                String valeur = null;
                                if (request.getParameterMap().containsKey(cle1)) {
                                    valeur = request.getParameter(cle1);
                                } else if (request.getParameterMap().containsKey(cle2)) {
                                    valeur = request.getParameter(cle2);
                                }

                                if (valeur != null && !valeur.isEmpty()) {
                                    Object convert = utilitaire.ConvertType(valeur, itemClass);
                                    listeObjets.add(convert);
                                }

                            } else {
                                Object itemInstance = itemClass.getDeclaredConstructor().newInstance();
                                String basePrefix = prefixeParam + "[" + index + "]";
                                utilitaire.remplirObjet(itemInstance, itemClass, basePrefix, request);
                                listeObjets.add(itemInstance);
                            }
                        }
                        arguments[i] = listeObjets;

                    } else if (param.getType() == MapFile.class) {
                        String nomParamLower = nomParam.toLowerCase();

                        MapFile mapFile = utilitaire.extraireMapFile(request, nomParam);
                        if (mapFile == null) {
                            mapFile = utilitaire.extraireMapFile(request, nomParamLower);
                        }
                        arguments[i] = mapFile;
                    } else {
                        Object objInstance = param.getType().getDeclaredConstructor().newInstance();
                        utilitaire.remplirObjet(objInstance, param.getType(), nomParam, request);
                        arguments[i] = objInstance;
                    }
                    System.out.println("Nom du paramètre réfléchi : " + param.getName());
                    System.out.println("Clés disponibles dans la requête : " + request.getParameterMap().keySet());

                }

                if (methodeAExecuter.isAnnotationPresent(Auth.class)) {
                    HttpSession httpSession = request.getSession(false);
                    String idSession = (httpSession != null) ? httpSession.getId() : null;

                    Session userSession = (idSession != null) ? session.get(idSession) : null;

                    boolean estConnecte = false;
                    if (userSession != null && authSessionKey != null) {

                        Object valeurAuth = userSession.get(authSessionKey);
                        if (valeurAuth != null) {
                            estConnecte = true;
                        }
                    }

                    if (!estConnecte) {
                        if (this.loginPage != null && !this.loginPage.isEmpty()) {
                            request.setAttribute("erreur", "Veuillez vous connecter pour accéder à cette ressource.");
                            String loginPagePath = this.prefix + this.loginPage + this.suffix;
                            RequestDispatcher dispatcher = request.getRequestDispatcher(loginPagePath);
                            dispatcher.forward(request, response);
                            return;
                        } else {
                            throw new RuntimeException(
                                    "Accès refusé : Vous devez être connecté pour accéder à cette ressource.");
                        }
                    }

                    Auth auth = methodeAExecuter.getAnnotation(Auth.class);
                    String[] roles = auth.roles();

                    boolean estAutorise = false;
                    if (roles == null || roles.length == 0) {
                        estAutorise = true;
                    } else if (userSession != null) {
                        Object valeurRole = userSession.get(this.roleSession);
                        if (valeurRole != null) {
                            String roleUtilisateur = valeurRole.toString();
                            for (String r : roles) {
                                if (roleUtilisateur.equalsIgnoreCase(r)) {
                                    estAutorise = true;
                                    break;
                                }
                            }
                        }
                    }
                    if (!estAutorise) {
                        if (this.loginPage != null && !this.loginPage.isEmpty()) {
                            request.setAttribute("erreur",
                                    "Vous n'avez pas le droit nécessaire pour executer cette méthode");
                            String loginPagePath = this.prefix + this.loginPage + this.suffix;
                            RequestDispatcher dispatcher = request.getRequestDispatcher(loginPagePath);
                            dispatcher.forward(request, response);
                            return;
                        } else {
                            throw new RuntimeException(
                                    "Accès refusé : Vous n'avez pas le droit nécessaire pour executer cette méthode");
                        }
                    }
                }

                Object resultat = methodeAExecuter.invoke(instanceControleur, arguments);

                if (methodeAExecuter.isAnnotationPresent(WebAPI.class)) {

                    response.setContentType("application/json");
                    response.setCharacterEncoding("UTF-8");

                    ObjectMapper objectMapper = new ObjectMapper();
                    String jsonConverti = objectMapper.writeValueAsString(resultat);

                    PrintWriter out = response.getWriter();
                    out.print(jsonConverti);
                    out.flush();

                } else if (resultat instanceof ModelAndView) {
                    response.setContentType("text/html");
                    PrintWriter out = response.getWriter();

                    ModelAndView mv = (ModelAndView) resultat;
                    String prochaineVue = mv.getViewName();

                    if (prochaineVue.startsWith("redirect:")) {
                        String targetUrl = prochaineVue.substring("redirect:".length());
                        response.sendRedirect(request.getContextPath() + targetUrl);
                        return;
                    }

                    for (Map.Entry<String, Object> attribut : mv.getAttribut().entrySet()) {
                        request.setAttribute(attribut.getKey(), attribut.getValue());
                    }
                    String cheminComplet = this.prefix + prochaineVue + this.suffix;
                    RequestDispatcher dispatcher = request.getRequestDispatcher(cheminComplet);
                    dispatcher.forward(request, response);
                } else {
                    response.setContentType("text/html");
                    PrintWriter out = response.getWriter();
                    out.println("<!DOCTYPE html>");
                    out.println("<h3>Route trouvée mais aucun ModelView renvoyé.</h3>");
                }

            } catch (Exception e) {
                response.setContentType("text/html");
                PrintWriter out = response.getWriter();
                e.printStackTrace(out);
                out.println("<!DOCTYPE html>");
                out.println("<h3>Erreur lors de l'exécution de la méthode : " + e.getMessage() + "</h3>");
            }
        } else

        {
            response.setContentType("text/html");
            PrintWriter out = response.getWriter();
            out.println("<!DOCTYPE html>");
            out.println("<h3> Aucune méthode ne correspond à l'URL : " + path + ",methode " + requestMethod + "</h3>");
            out.println("<h3>Liste des routes disponibles :</h3>");
            for (Map.Entry<UrlMethod, Mapping> exist : this.mappingUrls.entrySet()) {
                UrlMethod methode = exist.getKey();
                Mapping mapping = exist.getValue();
                out.println("URL  : " + methode.getUrl() + ", Méthode : " + methode.getMethod() + "<br>");
                out.println("Classe : " + mapping.getControllerInstance().getName() + "<br>");
                out.println("Méthode associée : " + mapping.getMethode().getName() + "()<br>");
            }
        }

    }
}
