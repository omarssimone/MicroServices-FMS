[![Review Assignment Due Date](https://classroom.github.com/assets/deadline-readme-button-22041afd0340ce965d47ae6ef1cefeee28c7c493a6346c4f15d667ab976d596c.svg)](https://classroom.github.com/a/PruleB4U)
# A Microservices-based file management system
## Lab 02 - Integrating PostgreSQL and MinIO for persistent storage

### Group 07 - Members
- Emiliana Marziano - s337448
- Alessia Priotti - s343737
- Lorenzo Ronco - s343512
- Omar Simone - s343432

### Project Overview
This project implements a microservices-based file management system that allows users to upload, store, and manage files efficiently. 
The system uses PostgreSQL for metadata storage and MinIO for object storage, ensuring scalability and reliability.
The project is based on Docker Compose for easy deployment and management of services.
The system can be seen as an extension of the previous lab, where a file management system was implemented using only in-memory storage.
Here, an improvement is made by integrating persistent storage solutions to ensure data durability and reliability.

The main components of the system include:
- **API endpoints**: Handle requests and responses, leveraging services.
- **File Service**: Manages file downloads.
- **Upload Service**: Manages file uploads and deletions.
- **Database**: PostgreSQL instance for storing metadata.
- **Object Storage**: MinIO instance for storing files.
- **Docker Compose**: Orchestrates the deployment of all services.
- **Client Application**: A simple interface for users to interact with the file management system.
- **Logging and Monitoring**: Tools to monitor the behaviour and performance of the services and the general system.
- **Testing Suite**: Tests to ensure the functionality and reliability of the system.

### Starting the Project
To start the project, Docker has to run first. 
This can be done by executing the following command in the terminal:

```
    docker compose up -d
```

An alternative way is to use Docker Desktop GUI to start the services defined in the `docker-compose.yml` file.
Either way, two containers will be started: one for PostgreSQL and one for MinIO.
Then, the TusUploaderServiceApplication can be run for handling file uploads and downloads, along with the API endpoints.
The client application can be accessed via a web browser to interact with the file management system. 
It is reachable at `http://localhost:8080`.

### Database Schema
The PostgreSQL database schema consists of the following table:
- **upload**: This table stores metadata about the files uploaded to the system.
  - `id` (VARCHAR): Unique identifier for each file.
  - `filename` (VARCHAR): Name of the file.
  - `content_type` (VARCHAR): Type of the file.
  - `upload_length` (BIGINT): Size of the file in bytes.
  - `created_at` (TIMESTAMP): Timestamp of when the file was uploaded.
  - `expires_at` (TIMESTAMP): Timestamp of the expiration of the upload.
  - `current_offset` (BIGINT): Offset to use for next patch.
  - `total_offset` (BIGINT): Last offset available.
  - `completed_at` (TIMESTAMP): Timestamp of when the upload was completed.
  - `bucket` (VARCHAR): Name of the MinIO bucket where the file is stored.
  - `object_key` (VARCHAR): Key of the object in the MinIO bucket.
  - `checksum` (VARCHAR): Checksum of the file for integrity verification.
  - `next_part_index` (INT): Index of the next part to be uploaded.
  - `status` (VARCHAR): Status of the upload (PENDING, COMPLETED, FAILED, EXPIRED, UPLOADING).
  - `merge_mode` (VARCHAR): Mode used for merging parts (SERVER_SIDE, CLIENT_SIDE).
  - `version` (BIGINT): Version number for optimistic locking,
  - `final_checksum` (VARCHAR): Final checksum of the file at completion.

Once a post request is made to upload a file, a new entry is created in the `upload` table with the relevant metadata. 
As the file is uploaded in parts, the `current_offset` and `total_offset` fields are updated accordingly. 
The record is modified as the uploading process progresses, and once the upload is complete, the `completed_at` field is set, and the `status` is updated to *COMPLETED*.

To keep track of the sizes of the files, a separate table named `upload_part_sizes` is created.
This table contains the following fields:
- `upload_id` (VARCHAR): Unique identifier for each file, referencing the `upload` table.
- `part_index` (INT): Index of the part.
- `part_size` (BIGINT): Size of the part in bytes.

### Repositories
The system uses Spring Data JPA repositories to interact with the PostgreSQL database.
The main repository is the `UploadRepository`, which provides methods to perform CRUD operations on the `upload` table.
The repository leverages Spring Data JPA's capabilities to simplify database interactions and ensure efficient data access.
It includes a custom method to find expired uploads based on the current timestamp and stored status.

```
    @Query("SELECT u FROM Upload u WHERE u.expiresAt < :now AND u.status NOT IN ('DELETED', 'EXPIRED', 'COMPLETED')")
    fun findExpiredUploads(@Param("now") now: Instant): List<Upload>
```

### DTOs
The Data Transfer Objects (DTOs) used in the system include:
- **FileMetadataDTO**: Represents the metadata of a file, including its ID, filename, content type, upload length, creation timestamp, completion timestamp and status.
- **UploadDTO**: Represents the data required for uploading a file, including the filename, content type, upload length, expiration timestamp, merge mode, version, status, bucket name, object key and others.

### MinIO Bucket Layout and Configuration
A MinIO instance is used for object storage in this system.
It is configured to run as a Docker container alongside the PostgreSQL database.
A configuration file is provided to set up the MinIO instance with the necessary access credentials and bucket policies.
It also ensures that the bucket used for storing uploaded files is created if it does not already exist.

The MinIO object storage is organized into buckets to store the uploaded files.
Each file is stored as an object within a specific bucket, with the following layout:
- **Bucket Name**: A unique name for the bucket, set as default to *uploads*.
- **Object Key**: A unique key for each file within the bucket, based on the upload ID and part index for multipart uploads.

An example layout for a file with ID `file123` uploaded in parts would be:
```uploads/
  ├── file123/parts/0
  ├── file123/parts/1
  ├── file123/parts/2
  ...   
```

After the upload is finalized, the parts are merged into a single object inside the `final` directory:
```uploads/
  ├── file123/final/filename.ext
```

### Services
The system consists of five main services:
- **File Service**: Responsible for handling file download requests. It retrieves the file metadata from PostgreSQL and fetches the corresponding file from MinIO.
- **Upload Service**: Manages file uploads, including creating new upload records in PostgreSQL and storing file parts in MinIO. It also handles the merging of file parts once the upload is complete.
- **Upload Clean Up Service**: Periodically checks for expired uploads and cleans up the storage.
- **Storage Service**: Interfaces with MinIO to perform operations such as uploading, downloading, and deleting files.
- **Checksum Service**: Responsible for calculating and verifying checksums of files to ensure data integrity during uploads and downloads.

#### File Service
A file service is implemented to handle file download requests. 
When a user requests to download a file, the service retrieves the file metadata from the PostgreSQL database and fetches the corresponding file from MinIO.
It leverages the Storage Service to interact with MinIO and streams the file back to the user.
It includes the following methods:
- `getFiles`: Retrieves a list of all files available for download. If a status is provided, it filters the files based on the specified status.
- `getFileById`: Downloads a specific file based on its ID. In case the file is not found, it throws a `FileNotFoundException`.
- `updateFileMetadata`: Updates the metadata (filename) of a specific file in the PostgreSQL database.
- `deleteFile`: Deletes a specific file based on its ID. It adopts a soft delete approach by marking the file as deleted in the database without removing it from MinIO. This allows for potential recovery of deleted files with future implementations.
- `getFileStream`: Retrieves the file stream for a specific file based on its ID. This method is used internally to fetch the file data from MinIO.

#### Upload Service
The upload service manages file uploads, including creating new upload records in PostgreSQL and storing file parts in MinIO.
It also handles the merging of file parts once the upload is complete.
It includes the following methods:
- `createUpload`: Creates a new upload record in the PostgreSQL database and initializes the upload process.
- `getOffset`: Retrieves the current offset for a specific upload.
- `getUpload`: Retrieves the upload information for a specific upload ID.
- `patchUpload`: Handles the upload of a file part, updating the current offset and storing the part in MinIO.
- `finalizeUpload`: Finalizes the upload process by merging the file parts and updating the upload record in PostgreSQL.
- `deleteUpload`: Deletes a specific upload based on its ID. It removes the file or its parts in MinIO, while it updates its status in PostgreSQL.

#### Upload Clean Up Service
The upload clean up service periodically (every hour) checks for expired uploads and cleans up the storage.
Its main method `cleanupExpiredUploads` performs the following steps:
- Retrieves a list of expired uploads from the PostgreSQL database by filtering them.
- For each expired upload, it deletes the corresponding file or its parts from MinIO using the Storage Service.
- Updates the status of the expired upload in PostgreSQL to indicate that it has been cleaned up

A second method is provided only to testing purposes.

#### Storage Service
The storage service interfaces with MinIO to perform operations such as uploading, downloading, and deleting files.
It includes the following methods:
- `putObject`: Uploads a file chunk to MinIO.
- `getObject`: Retrieves an object from MinIO.
- `deleteObject`: Deletes a single object from MinIO.
- `deleteObjects`: Deletes multiple objects from MinIO.
- `listObjects`: Lists all objects in a specific MinIO bucket.
- `composeObject`: Merges multiple objects into a single object in MinIO for server-side merging.

#### Checksum Service
The checksum service is responsible for calculating and verifying checksums of files to ensure data integrity during uploads and downloads.
It is an additional feature implemented in this lab to enhance the reliability of the file management system.
The tus protocol supports the use of checksums to verify the integrity of uploaded file parts. 
The `Upload-Checksum` and `Tus-Checksum-Algorithm` headers are used to provide checksum information during the upload process.
These were added to the Options and Patch requests to allow clients to send checksum information along with the file parts.

The Checksum Service includes the following methods:
- `calculateChecksum`: Calculates the checksum of a given file part using the specified algorithm.
- `verifyObjectChecksum`: Verifies the checksum of a file part against the provided checksum value.
- `calculateChunkChecksum`: Calculates the checksum for a specific chunk of a file during the upload process.
- `parseChecksumHeader`: Parses the checksum header to extract the algorithm and checksum value.
- `updateDigest`: Updates the checksum digest with new data during the upload process.

### Merging Policy
The possible merging policies for uploaded file parts are:
- **Server-Side Merging**: The server merges the uploaded file parts into a single object in MinIO. This approach reduces the amount of data transferred back to the client and simplifies the upload process. The `composeObject` method in the Storage Service is used to perform server-side merging.
- **Client-Side Merging**: The client is responsible for merging the uploaded file parts into a single file before sending it to the server. This approach gives more control to the client over the merging process but requires additional data transfer. In this case, the server simply stores the uploaded file as a single object in MinIO without performing any merging.

While server-side merging can be more efficient in terms of data transfer, it may introduce additional complexity on the server side.
As far as client-side merging is concerned, it can be simpler for the server but may require more bandwidth and processing on the client side.
In terms of portability, client-side merging can be more flexible as it does not rely on specific server capabilities.

Both merging policies are supported, but there is a threshold of 5MB. 
If the file size is less than or equal to 5MB, client-side merging is enforced to optimize performance and reduce server load.
On the other hand, if the file size exceeds 5MB, server-side merging is used to leverage the capabilities of MinIO for efficient object composition.

A check is performed on the checksum provided by the client during the finalization of the upload to ensure data integrity.

When the upload is finalized, the status of the upload is updated to *COMPLETED*, and the `completed_at` timestamp is set.
On the other hand, if any error occurs during the upload process, the status is updated to *FAILED*.


### Controllers
Controllers are implemented to handle API requests related to file management and uploads.
They leverage the services to perform the necessary operations and return appropriate responses to the clients.

#### File Controller
The File Controller includes the following endpoints:
- `GET /files`: Retrieves a list of all files available for download. If a status query parameter is provided, it filters the files based on the specified status.
- `GET /files/{id}`: Retrieves a specific file based on its ID.
- `PATCH /files/{id}`: Updates the metadata (filename) of a specific file in the PostgreSQL database.
- `DELETE /files/{id}`: Deletes a specific file based on its ID.
- `GET /files/{id}/download`: Downloads a specific file based on its ID.

The delete operation adopts a soft delete approach by marking the file as deleted in the database without removing it from MinIO.
This allows for potential recovery of deleted files with future implementations.

#### Upload Controller
The Upload Controller includes the following endpoints:
- `POST /uploads`: Creates a new upload record in the PostgreSQL database and initializes the upload process.
- `HEAD /uploads/{id}`: Retrieves the current offset for a specific upload.
- `PATCH /uploads/{id}`: Handles the upload of a file part, updating the current offset and storing the part in MinIO.
- `DELETE /uploads/{id}`: Deletes a specific upload based on its ID.
- `OPTIONS /uploads/`: Provides information about the supported extensions (termination, creation, expiration, checksum) and headers for the upload resource.

### Exception Handling
Custom exceptions are implemented to handle various error scenarios in the file management system.
These exceptions provide meaningful error messages and appropriate HTTP status codes to the clients.
The upload server implements a global exception handling mechanism using Spring's `@RestControllerAdvice` annotation.
This allows for centralized handling of exceptions thrown by the controllers and services.
Here the exceptions are mapped to appropriate HTTP status codes and error messages.
The exception handler covers the following scenarios:
- `UploadNotFoundException` - Maps to `404 Not Found`
- `InvalidOffsetException`, `UploadAlreadyCompletedException`, `UploadConflictException`, and `UploadOffsetMismatchException` - Maps to `409 Conflict`
- `InvalidTusVersionException` - Maps to `412 Precondition Failed`
- `UnsupportedTusMediaTypeException` - Maps to `415 Unsupported Media Type`
- `UploadGoneException` - Maps to `410 Gone`
- `UploadLengthExceededException` - Maps to `413 Payload Too Large`
- `UploadBadRequestException` - Maps to `400 Bad Request`
- `UploadStorageException - Maps to `503 Server Unavailable`
- `ChecksumMismatchException` - Maps to `400 Unprocessable Entity` (The TUS specification defines error code 460 for this case, but since it is not a standard HTTP status code supported by Spring, 400 is used instead.)

### Logging and Testing
Logging is implemented using Spring Boot's built-in logging framework.
Extensive logging statements are added throughout the services and controllers to capture important events, errors, and debugging information.
Aside from showing logs in the console, they are also saved in log files for further analysis.
This file resets at each application start. It is stored in the `logs` directory with the name `tusuploader.log`.

A comprehensive testing suite is implemented to ensure the functionality and reliability of the file management system.
Apart from the tests written in the previous lab, additional tests are added to cover the new features and functionalities introduced in this lab.
Some tests were written to cover the newly integrated checksum functionality, ensuring that checksums are calculated and verified correctly.
Other tests were written for the new file controller endpoints, verifying that file metadata can be updated and files can be managed correctly.

### Client Application
A simple client application is provided to interact with the file management system.
The client application allows users to upload files, view the list of uploaded files, download files, and manage file metadata.
It provides a user-friendly interface for interacting with the API endpoints and services.
The client application is built using HTML, CSS, and JavaScript, and it communicates with the backend services via RESTful API calls.
It is accessible via a web browser at `http://localhost:8080`.

The homepage is divided into two main sections:
- **File Upload Section**: This section allows users to select a file from their local system and upload it to the server.
- **File Management Section**: This section displays a list of all uploaded files, along with their metadata. Users can download files, update file metadata (filename), and delete files from this section.

It appears as follows:

<div>
    <div>   
        <img src="img/choose_file.png" alt="Homepage" width="800"/>
        <img src="img/success_message.png" alt="Success message" width="300"/>
        <img src="img/progress bar.png" alt="Progress bar" width="300"/>
    </div>
    <div>
        <img src="img/file_manager.png" alt="File manager" width="800"/>
        <img src="img/edit_filename.png" alt="File manager edit" width="200"/>
        <img src="img/delete_file.png" alt="File manager delete" width="200"/>
    </div>
</div>

The file to upload can be selected using the `Choose File` button.
The upload process starts automatically once the `Upload` button is clicked.
If the file is smaller than the Chunk Size (5MB as default), it is uploaded in a single request.
Otherwise, it is uploaded in multiple chunks, and a progress bar shows the upload progress.
Once the upload is complete, a success message is displayed to the user.

The file management section displays a table with the list of all uploaded files.
Each row in the table represents a file and displays its metadata, including ID, filename, content type, status, size, timestamp of creation and possible actions to perform.
The latter include:
- **Download**: Clicking the `Download` button initiates the download of the corresponding file.
- **Edit Filename**: Clicking the `Edit` button allows the user to modify the filename of the corresponding file. 
  A prompt appears where the new filename can be entered.
- **Delete**: Clicking the `Delete` button performs a soft delete (explained above).