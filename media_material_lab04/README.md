[![Review Assignment Due Date](https://classroom.github.com/assets/deadline-readme-button-22041afd0340ce965d47ae6ef1cefeee28c7c493a6346c4f15d667ab976d596c.svg)](https://classroom.github.com/a/y1GmoBve)

# A Microservices-based file management system
## Lab04 – Authentication, Authorization & Access Control

### Group 07 - Members
- Emiliana Marziano - s337448
- Alessia Priotti - s343737
- Lorenzo Ronco - s343512
- Omar Simone - s343432

### Project Overview
This project implements a microservices-based file management system that allows users to upload, store, and manage files efficiently.
The system uses PostgreSQL for metadata storage and MinIO for object storage, ensuring scalability and reliability.
In this laboratory, the system was further extended to achieve secure file storage and access control in a distributed environment.
Four principal modules are present:
- An **API Gateway** that routes requests, acts as a reverse proxy and logout initiator;
- A **File Service** responsible for file persistence and metadata management;
- A **User Detail Service** that manages user identities and attributes.
- A **React Frontend** that provides a basic user interface for easy interaction with the system.

Services communicate over HTTP and integrate authentication and authorization through Keycloak and JWT.
A React-based frontend provides an intuitive user interface for seamless interaction with the system, using the Single Page Application pattern.
It substitutes the previous frontend implementation, which was tightly coupled with the File Service and was not implemented in React.

#### Api Gateway
The API Gateway serves as the single entry point for all client requests, routing them to the appropriate microservices based on the request type and user roles.
It handles authentication by validating JWT tokens issued by Keycloak and forwards them to the downstream services.
The gateway also manages logout requests, ensuring that user sessions are properly terminated.
Overall, the Api Gateway centralizes cross-cutting concerns such as authentication, logging, and request routing, enhancing the system's scalability and maintainability.

#### File Service and User Detail Service
The File Service is responsible for handling all file-related operations, including uploading, downloading, updating, and deleting files.
It interacts with MinIO for object storage and PostgreSQL for metadata management.
The User Detail Service manages user identities, roles, and attributes.
The services enforce access control policies based on user roles and permissions defined in Keycloak, ensuring that users can only access files they are authorized to view or modify.
The File Service also implements logging and error handling to ensure robust operation.
These backend services expose a RESTful API that the frontend can interact with to perform file or user operations.
They operate as a OAuth2 Resource Servers, validating incoming JWT tokens to ensure secure access to its endpoints.

### How to run the system
To run the system, Docker and Docker Compose must run on your machine.
All modules (User Detail Service, File Service and Api Gateway) are contained in separate folders within the project directory (lab05-g07), which is the root of the project.
A root `compose.yaml` file orchestrates the deployment of all services, ensuring seamless communication and integration.
This decision was made to facilitate the management and scalability of the system.
When the build command is run from the root directory, all the modules are built together, ensuring that all components are up-to-date and compatible with each other.
Each module can then run independently, allowing for modular development and testing.
The module File Service contains the previous labs implementation, with the addition of the new features such as RBAC and ACL rules.
It is reachable at the port `8080`.
The second module, User Detail Service, is reachable at the port `8081`.
As authentication and authorization are now handled by Keycloak, the User Detail Service is responsible for managing user identities and attributes.
The third module, Api Gateway, is reachable at the port `8090`.
The React frontend is reachable at `http://localhost:8090` (root), or at `http://localhost:8090/ui` (alternative), or at `http://localhost:5173`.
To run the frontend, navigate to the `FilePortalFrontend` folder and run the following commands:
```bash
npm install
npm run dev
```

### Authorization model
Up to this lab, the system did not implement any authorization model, allowing any user to access all resources (no login was implemented, therefore users were always not authenticated nor authorized).
This approach posed significant security risks, as it did not restrict access based on user roles or permissions.
Furthermore, it did not reflect real-world scenarios where different users have varying levels of access to resources.
To face these issues, Keycloak and a combined authorization model based on Role-Based Access Control (RBAC) and Access Control Lists (ACL) have been implemented.

The architecture now includes **Keycloak** as the Identity and Access Management (IAM) solution.
It is deployed as a separate service within the Docker Compose setup, ensuring seamless integration with the existing microservices architecture.
Keycloak manages user authentication, roles, and permissions, providing a robust framework for secure access control.
Users are assigned roles such as "admin", "manager", and "staff", each with specific permissions that dictate their access levels within the system.

#### Keycloak Configuration
Keycloak is configured with a realm named `file-management`, which encapsulates all the users and roles related to the file management system.
Three roles are defined within this realm:
- **admin**: Users with this role have full access to all resources (both files and users) and can perform any action within the system.
- **manager**: Users with this role can upload, modify, and delete files within their department but cannot manage user roles or permissions. Files shared with them from other departments are also accessible.
- **staff**: Users with this role can manage their own files. Files shared with them from other users are also accessible.

#### RBAC
**Role-Based Access Control** (RBAC) is implemented to manage permissions based on user roles.
In simpler terms, RBAC asses *who* can perform *which* kinds of actions.
They act at coarse-grained level, determining what actions users can perform based on their assigned roles.
Each role is associated with a set of permissions that define what actions users with that role can perform.
For example, an "admin" can perform all actions, while a "staff" member has limited access.

In this system, RBAC is enforced at the controller level.
Each controller method is annotated with `@PreAuthorize`, which is used to define role-based access control for each endpoint.

For example, in the User Detail Service, the `getAllUsers` method is managed as follows:
```kotlin
    @PreAuthorize("hasAnyRole('admin', 'serviceaccount-fileservice')")
    fun getAllUsers(
        @RequestParam(required = false) department: String?,
        @PageableDefault(size = 20, sort = ["fullName"]) pageable: Pageable
    ): Page<UserDTO> {
        return if (department!=null){
            userService.getAllByDepartment(department, pageable)
        } else {
            userService.getAll(pageable)
        }
    }
```

In general, all user-related endpoints are solely accessible to the "admin" or "serviceaccount-fileservice" roles.

In the File Service, the endpoints are managed as follows:
```kotlin
    @PreAuthorize("hasAnyRole('admin', 'manager', 'staff')")
    fun uploadFile(@ModelAttribute request: UploadFileRequest): FileDetailDTO {
        ...
    }
```

Here, the `uploadFile` method is accessible to users with the "admin", "manager", or "staff" roles.
This is due to the types of actions that can be performed on files, which are more permissive compared to user management.
In general, all file-related endpoints are accessible to all roles, with further restrictions applied through ACLs at the service level.

#### ACL
**Access Control Lists** (ACL) are implemented to provide fine-grained access control at the resource level.
ACLs specify *which* resources the actions can be performed on, based on the identity of the user or their role.
In this system, ACLs are used to manage access to individual files based on ownership and sharing.
For example, a user can share a file with specific users or roles, granting them read or write access as needed.

These are applied in services rather than in controllers.

A `SecurityUtils` object is created to extract user information from the JWT token.
It provides the following methods:
- `getAuthenticatedUserId(): String`: retrieves the user ID of the authenticated user from the JWT token.
- `isAdmin() : Boolean`: checks if the authenticated user has the "admin" role.
- `isManager() : Boolean`: checks if the authenticated user has the "manager" role.

In the File Service, the `FileService` class is modified to include authorization checks based on ACL.
Before performing any file operation, the service checks if the authenticated user has the necessary permissions using the following general logic:
- If the user is an admin, they have full access to all files.
- If the user is a manager, they can access files owned by users in their department or files shared with them.
- If the user is a staff member, they can only access files they own or files shared with them.

If the user does not have the required permissions, an `AccessDeniedException` is thrown.

An example of these rules is the `updateFileMetadata` method in the `FileService` class:
```kotlin
    fun updateFileMetadata(id: String, request: UpdateFileRequest): FileDetailDTO {
        val userId = SecurityUtils.getAuthenticatedUserId()
        val isAdmin = SecurityUtils.isAdmin()
        val isManager = SecurityUtils.isManager()
        ...
        val isSharedWithUser = file.shares.any { it.sharedWithUserId == userId }

        val canUpdate = when {
            isAdmin -> true
            file.ownerId == userId -> true                                    // owner
            isSharedWithUser -> true                                          // shared with user
            isManager -> {                                                    // manager: owner in their department
                val dept = userServiceClient.getUserDepartment(userId)
                if (dept != null) {
                    val deptUsers = userServiceClient.getUsersInDepartment(dept)
                    deptUsers.contains(file.ownerId)
                } else {
                    false
                }
            }
            else -> false
        }

        if (!canUpdate) {
            throw AccessDeniedException("User $userId is not authorized to update file $id")
        }
        ...
        return updated.toDetailDTO()
    }
```

Another example is the `createShare` method in the `FileShareService` class:
```kotlin
fun createShare(fileId: String, userId: String, permission: SharePermission): FileShareDTO {
    ...
    val caller = currentUserId()
    val admin = isAdmin()
    val manager = isManager()

    val canCreate = when {
        admin -> true
        manager -> {
            val deptUsers = managerDeptUsers(caller)
            deptUsers.contains(file.ownerId)
        }
        else -> file.ownerId == caller
    }

    if (!canCreate) {
        throw AccessDeniedException("User $caller is not authorized to create share for file $fileId")
    }
    ...
    return saved.toDTO()
}
```

#### The benefits of combining RBAC and ACL
Combining RBAC and ACL provides a comprehensive authorization model that leverages the strengths of both approaches.
RBAC simplifies the management of permissions by grouping them into roles, making it easier to assign and modify access levels.
ACLs provide fine-grained control over resource access, allowing for more specific permissions based on user identity and resource ownership.
This combination ensures that users have appropriate access based on their roles while also allowing for detailed control over individual resources.
It enhances security by ensuring that access is granted based on both role and specific resource permissions, reducing the risk of unauthorized access.

#### JWT structure and token propagation
The system uses **JSON Web Tokens** (JWT) for authentication and authorization.
When a user logs in through the React frontend, Keycloak issues a JWT token that contains user information, roles, and permissions.
This token is then included in the Authorization header of subsequent HTTP requests to the API Gateway and backend services.
The backend services validate the JWT token to ensure that the request is authenticated and authorized.
Classes and methods responsible for extracting and validating JWT tokens have been implemented in both the API Gateway and backend services.
The classes `KeycloakRealmRoleConverter` and `SecurityConfig` (in FileService and UserDetailService) handle the extraction of roles from the JWT token and configure the security settings for the services.
The classes `TokenRelayFilter`, `SecurityConfig` (in Api Gateway) and `GatewayConfig` manage the propagation of the JWT token from the frontend to the backend services through the API Gateway.

#### Machine-to-machine patterns
File Service and User Detail Service communicate using the **Client Credentials** flow.
They have to communicate, since File Service needs to retrieve user information from User Detail Service to enforce ACL rules.
When File Service needs to call User Detail Service, it first obtains a JWT token from Keycloak using its client credentials (client ID and client secret).
This token is then included in the Authorization header of the HTTP request to User Detail Service.
This is visible in the `UserServiceClient` class, which is responsible for making HTTP requests to User Detail Service.
User Detail Service then validates the token.

This pattern ensures secure communication between microservices, allowing them to authenticate and authorize requests without user intervention.
It is mainly used when the client (File Service in this case) needs to access resources or perform actions on behalf of itself rather than on behalf of a user.
It differs from the Authorization Code flow used by the frontend, where the client (React app) obtains a token on behalf of a user.
This flow is the most complex to implement, as it requires managing client credentials and token retrieval within the service.
It requires the user to be involved and the presence fo a web browser.

### React Frontend
The frontend of the file management system has been completely redesigned and implemented using **React** (version 18.2), **TypeScript** (version 5.2) and **Vite** (version 5.0).
This new implementation follows the **Single Page Application** (SPA) pattern, providing a more dynamic and responsive user experience.
The React frontend interacts with the backend services through the API Gateway (port 8090), which handles routing and authentication.
The frontend uses the **Authorization Code flow** to authenticate users via Keycloak.

The module created follows this structure:
```
FilePortalFrontend/
├── src/
│   ├── components/                         # Reusable UI components
│   │   ├── Layout.tsx                      # Main layout wrapper
│   │   ├── Navigation.tsx                  # Role-aware navigation bar
│   │   └── ProtectedRoute.tsx              # Route protection wrapper
│   ├── context/                                
│   │   └── AuthContext.tsx                 # Authentication state management
│   ├── pages/                              # Application pages
│   │   ├── LandingPage.tsx                 # Public landing page
│   │   ├── DashboardPage.tsx               # User dashboard
│   │   ├── FilesPage.tsx                   # File list/management
│   │   ├── UploadPage.tsx                  # File upload interface
│   │   └── TeamFilesPage.tsx               # Team files (Manager role)
│   ├── services/
│   │   └── api.ts                          # API client (gateway-only)
│   ├── types/
│   │   └── index.ts                        # TypeScript type definitions
│   ├── __tests__/                          # Frontend tests
│   │   ├── AlertDialog.cond.test.tsx       # AlertDialog conditional rendering test
│   │   ├── errorHandling.test.tsx          # Error handling test for 401 and 403
│   │   ├── ProtectedRoute.test.tsx         # ProtectedRoute component behavior test
│   │   └── UserTable.cond.test.tsx         # UserTable conditional     
│   ├── mocks/                              # Mock Service Worker files for testing
│   │   ├── server.ts                       # Mock Service Worker server setup
│   │   └── handler.ts                      # Mock Service Worker setup for testing
│   ├── App.tsx                             # Root component with routing
│   ├── main.tsx                            # Application entry point
│   ├── setupTests.ts                       # Test setup
│   └── index.css                           # Global styles
├── index.html                              # HTML template
├── vite.config.ts                          # Vite configuration
├── tsconfig.json                           # TypeScript configuration
├── jest.config.mjs                         # Jest configuration
└── package.json                            # Dependencies
```

The frontend communicates with the backend services through the following endpoints exposed by the API Gateway:

**Authentication Endpoints**

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/auth/userinfo` | GET | Retrieve authenticated user info |
| `/oauth2/authorization/keycloak` | GET | Initiate OAuth2 login |
| `/logout` | GET | RP-initiated logout |

**File Service Endpoints**

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/files` | GET | List accessible files |
| `/api/files/upload` | POST | Upload new file |
| `/api/files/{id}/download` | GET | Download file |
| `/api/files/{id}` | DELETE | Delete file |
| `/api/files/{id}/metadata` | GET | Get file metadata |

**User Service Endpoints (via Gateway)**

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/users` | GET | List users (admin) |
| `/api/users/{id}` | GET | Get user details |

#### Features implemented
The frontend has a landing page accessible to all users, including unauthenticated ones.
It provides information about the file management system and prompts users to sign in.
It appears as follows:
<div style="text-align: center;"> 
    <img src="landing_page.png" alt="Landing Page" width="600"/>
</div>

Once authenticated, users are redirected to their dashboard, which displays an overview of their files and recent activity.
The dashboard for an admin user appears as follows:
<div style="text-align: center;"> 
    <img src="dashboard_page.png" alt="Dashboard Page" width="600"/>
</div>

From the dashboard, users can navigate to different sections of the application using the navigation bar.
The navigation bar is role-aware, displaying different options based on the user's role (admin, manager, staff).

When logged in as an admin, users can access the "Admin Panel" page, which allows them to view and manage all users in the system.
The Admin Panel appears as follows:
<div style="text-align: center;"> 
    <img src="admin_panel.png" alt="Admin Panel" width="600"/>
</div>

Users can also access the "My Files" page, which lists all files they have access to.
When logged in as admin, users can see all files in the system.
When logged in as manager, users can see files owned by users in their department and files shared with them.
When logged in as staff, users can see only their own files and files shared with them.
An example of the "My Files" page when logged in as an admin appears as follows:
<div style="text-align: center;"> 
    <img src="my_files_all.png" alt="My Files Page" width="600"/>
</div>

From here, users can download, delete, or share files by clicking on the buttons.
When clicking the "Share" button, an alert dialog appears, allowing users to share the file with other users by specifying their email and the desired permission level (read or write).
<div style="text-align: center;"> 
    <img src="share_file.png" alt="Share Dialog" width="300"/>
</div>
When clicking the "Delete" button, a confirmation dialog appears to prevent accidental deletions.
<div style="text-align: center;"> 
    <img src="delete_file.png" alt="Delete Confirmation Dialog" width="200"/>
</div>

Users can upload new files using the "Upload File" page, which provides a simple interface for selecting and uploading files.
The "Upload File" page appears as follows:
<div style="text-align: center;"> 
    <img src="upload_files.png" alt="Upload File Page" width="600"/>
</div>

#### Authentication flow
The authentication flow in the React frontend is designed to securely manage user sessions and access control.
It leverages the OAuth2 Authorization Code flow, with the API Gateway handling the authentication process.
It follows these steps:
1. **Login Initiation**
    - User has to click the "Sign In" button
    - The browser redirects the user to `/oauth2/authorization/keycloak`
    - The API Gateway handles OAuth2 Authorization Code Flow
    - The tokens are stored server-side only

2. **Session Management**
    - Session cookies are managed by the API Gateway
    - The frontend checks authentication status via `/api/auth/userinfo`
    - When users are not authenticated an HTTP 401 error code is thrown
    - When users are authenticated but not authorized an HTTP 403 error code is thrown

3. **Logout**
    - The browser redirects to `/logout`
    - The API Gateway performs RP-Initiated Logout with Keycloak
    - The session is invalidated
    - Users are redirected to the landing page

#### Demo users
To test the system, the following demo users have been created in Keycloak:
- **Admin User**
    - Username: bob_admin
    - Password: bob_admin
    - Email: bob_admin@email.com
    - First name: Bob
    - Last name: Verdi
- **Manager User**
    - Username: alice_manager
    - Password: alice_manager
    - Email: alice_manager@email.com
    - First name: Alice
    - Last name: Rossi
- **Staff User**
    - Username: alessia_staff
    - Password: alessia_staff
    - Email: alessia_staff@email.com
    - First name: Alessia
    - Last name: Bruno

### Architecture Diagram
To better illustrate the architecture of the system, the following diagram provides a simplified visual representation of the components and their main interactions:
<div style="text-align: center;">
    <img src="file_management_system.png" alt="Architecture Diagram" width="700"/>
</div>

To visualize the logout flow, the following sequence diagram illustrates the main steps involved in the logout process:
<div style="text-align: center;">
    <img src="logout_diagram.png" alt="Logout Sequence Diagram" width="700"/>
</div>

To visualize the upload file flow, the following sequence diagram illustrates the main steps involved in the file upload process:
<div style="text-align: center;">
    <img src="upload_diagram.png" alt="Upload File Sequence Diagram" width="700"/>
</div>

### Testing
Tests help ensure the reliability and correctness of the system, especially after the significant changes made to implement authentication, authorization, and access control.
Previously existing tests have been updated to reflect the new features of the system.
New tests have been added to specifically verify the new features and modules.

The User Detail Service and File Service have been tested using JUnit and Mockito.
These tests are located in the `src/test` folder of each service.

The tests in the User Detail Service cover the following aspects:
- User creation, retrieval, update, and deletion (unit tests)
- User endpoints (e2e tests)

The tests in the File Service cover the following aspects:
- File upload, download, update and deletion (e2e tests)
- Storage interaction (unit tests)
- Share service behavior (unit tests)
- Controller endpoints (unit tests)
- Checksum calculation (unit tests)

The new module Api Gateway has been tested as well.
These tests are located in the `src/test` folder of the Api Gateway module.
The tests cover the following aspects:
- FileService calling User Detail Service (e2e tests)
- Protected routes behavior (integration tests)

The frontend has been tested using React Testing Library, Jest, jsdom (to simulate the dom) and mvs (to mock the service worker).
These test are in the `frontend/src/__tests__` folder.
They test the following aspects:
- UserTable conditional rendering
- ProtectedRoute component behavior
- AlertDialog conditional rendering
- Error handling for error codes 401 and 403

The rest of the tests are manual tests performed during development to ensure the correct behavior of the system.
Some were performed using Postman to test the backend services directly.

### Limitations and Future Work
Despite the significant improvements made in this lab, there are still some limitations and areas for future work:
- The testing coverage could be further improved by adding more unit and integration tests, especially for edge cases, error handling and authentication.
- The frontend could be further tested with end-to-end tests to ensure the correct behavior of the entire system.
- The frontend could be enhanced with additional features (allowing all CRUD operations of users accounts from the admin panel, adding a delete option in shared files) and improved user experience. 