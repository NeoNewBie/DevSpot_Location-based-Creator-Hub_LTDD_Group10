/*
  DevSpot Creator Hub - SQL Server schema and demo data

  Run this script in SQL Server Management Studio or Azure Data Studio.
  It creates a separate DevSpotCreatorHub database and can be run repeatedly.
  Existing rows are not dropped or overwritten.
  All demo accounts use password: DevSpotDemo@2026!
  PBKDF2-SHA256 hashes are stored as ASCII bytes; this script does not enable app authentication.
*/

IF DB_ID(N'DevSpotCreatorHub') IS NULL
    CREATE DATABASE DevSpotCreatorHub;
GO

USE DevSpotCreatorHub;
GO

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET ARITHABORT ON;
SET NUMERIC_ROUNDABORT OFF;
GO

IF OBJECT_ID(N'dbo.Users', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Users (
        UserId       INT IDENTITY(1,1) PRIMARY KEY,
        Email        NVARCHAR(254) NOT NULL UNIQUE,
        FullName     NVARCHAR(120) NOT NULL,
        Role         VARCHAR(20) NOT NULL
                     CONSTRAINT CK_Users_Role CHECK (Role IN ('Creator', 'Recruiter', 'Admin')),
        AvatarUrl    NVARCHAR(500) NULL,
        PasswordHash VARBINARY(256) NULL,
        IsActive     BIT NOT NULL CONSTRAINT DF_Users_IsActive DEFAULT 1,
        CreatedAt    DATETIME2 NOT NULL CONSTRAINT DF_Users_CreatedAt DEFAULT SYSUTCDATETIME()
    );
END;

IF OBJECT_ID(N'dbo.UserPasswordResetTokens', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.UserPasswordResetTokens (
        UserId    INT PRIMARY KEY REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
        TokenHash BINARY(32) NOT NULL UNIQUE,
        ExpiresAt DATETIME2 NOT NULL,
        CreatedAt DATETIME2 NOT NULL CONSTRAINT DF_UserPasswordResetTokens_CreatedAt DEFAULT SYSUTCDATETIME()
    );
END;

IF OBJECT_ID(N'dbo.CreatorProfiles', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.CreatorProfiles (
        UserId          INT PRIMARY KEY REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
        Username        NVARCHAR(50) NOT NULL UNIQUE,
        Headline        NVARCHAR(150) NULL,
        Bio             NVARCHAR(1000) NULL,
        School          NVARCHAR(150) NULL,
        Major           NVARCHAR(120) NULL,
        Location        NVARCHAR(150) NULL,
        Latitude        DECIMAL(9,6) NULL,
        Longitude       DECIMAL(9,6) NULL,
        GithubUrl       NVARCHAR(500) NULL,
        PortfolioUrl    NVARCHAR(500) NULL,
        OpenToWork      BIT NOT NULL CONSTRAINT DF_CreatorProfiles_OpenToWork DEFAULT 1,
        LocationPrivacy VARCHAR(20) NOT NULL
                        CONSTRAINT DF_CreatorProfiles_LocationPrivacy DEFAULT 'Area'
                        CONSTRAINT CK_CreatorProfiles_LocationPrivacy
                            CHECK (LocationPrivacy IN ('Exact', 'Area', 'Hidden')),
        CONSTRAINT CK_CreatorProfiles_Latitude CHECK (Latitude IS NULL OR Latitude BETWEEN -90 AND 90),
        CONSTRAINT CK_CreatorProfiles_Longitude CHECK (Longitude IS NULL OR Longitude BETWEEN -180 AND 180)
    );
END;

IF OBJECT_ID(N'dbo.Companies', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Companies (
        CompanyId   INT IDENTITY(1,1) PRIMARY KEY,
        CompanyName NVARCHAR(150) NOT NULL UNIQUE,
        Description NVARCHAR(2000) NULL,
        Website     NVARCHAR(500) NULL,
        LogoUrl     NVARCHAR(500) NULL,
        Address     NVARCHAR(300) NULL,
        Latitude    DECIMAL(9,6) NULL,
        Longitude   DECIMAL(9,6) NULL,
        CompanySize NVARCHAR(30) NULL,
        CreatedAt   DATETIME2 NOT NULL CONSTRAINT DF_Companies_CreatedAt DEFAULT SYSUTCDATETIME(),
        CONSTRAINT CK_Companies_Latitude CHECK (Latitude IS NULL OR Latitude BETWEEN -90 AND 90),
        CONSTRAINT CK_Companies_Longitude CHECK (Longitude IS NULL OR Longitude BETWEEN -180 AND 180)
    );
END;

IF OBJECT_ID(N'dbo.RecruiterProfiles', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.RecruiterProfiles (
        UserId    INT PRIMARY KEY REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
        CompanyId INT NOT NULL REFERENCES dbo.Companies(CompanyId),
        Position  NVARCHAR(100) NULL
    );
END;

IF OBJECT_ID(N'dbo.Projects', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Projects (
        ProjectId       INT IDENTITY(1,1) PRIMARY KEY,
        CreatorId       INT NOT NULL REFERENCES dbo.CreatorProfiles(UserId),
        Title           NVARCHAR(200) NOT NULL,
        Tagline         NVARCHAR(128) NULL,
        Description     NVARCHAR(MAX) NULL,
        RepositoryUrl   NVARCHAR(500) NULL,
        DemoUrl         NVARCHAR(500) NULL,
        CoverImageUrl   NVARCHAR(500) NULL,
        Location        NVARCHAR(150) NULL,
        Latitude        DECIMAL(9,6) NULL,
        Longitude       DECIMAL(9,6) NULL,
        LocationPrivacy VARCHAR(20) NOT NULL
                        CONSTRAINT DF_Projects_LocationPrivacy DEFAULT 'Area'
                        CONSTRAINT CK_Projects_LocationPrivacy
                            CHECK (LocationPrivacy IN ('Exact', 'Area', 'Hidden')),
        Status          VARCHAR(20) NOT NULL
                        CONSTRAINT DF_Projects_Status DEFAULT 'Published'
                        CONSTRAINT CK_Projects_Status CHECK (Status IN ('Draft', 'Published', 'Archived')),
        CreatedAt       DATETIME2 NOT NULL CONSTRAINT DF_Projects_CreatedAt DEFAULT SYSUTCDATETIME(),
        CONSTRAINT UQ_Projects_Creator_Title UNIQUE (CreatorId, Title),
        CONSTRAINT CK_Projects_Latitude CHECK (Latitude IS NULL OR Latitude BETWEEN -90 AND 90),
        CONSTRAINT CK_Projects_Longitude CHECK (Longitude IS NULL OR Longitude BETWEEN -180 AND 180)
    );
END;

IF OBJECT_ID(N'dbo.Skills', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Skills (
        SkillId   INT IDENTITY(1,1) PRIMARY KEY,
        SkillName NVARCHAR(60) NOT NULL UNIQUE
    );
END;

IF OBJECT_ID(N'dbo.CreatorSkills', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.CreatorSkills (
        CreatorId INT NOT NULL REFERENCES dbo.CreatorProfiles(UserId) ON DELETE CASCADE,
        SkillId   INT NOT NULL REFERENCES dbo.Skills(SkillId),
        Level     TINYINT NOT NULL
                  CONSTRAINT DF_CreatorSkills_Level DEFAULT 3
                  CONSTRAINT CK_CreatorSkills_Level CHECK (Level BETWEEN 1 AND 5),
        CONSTRAINT PK_CreatorSkills PRIMARY KEY (CreatorId, SkillId)
    );
END;

IF OBJECT_ID(N'dbo.ProjectSkills', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ProjectSkills (
        ProjectId INT NOT NULL REFERENCES dbo.Projects(ProjectId) ON DELETE CASCADE,
        SkillId   INT NOT NULL REFERENCES dbo.Skills(SkillId),
        CONSTRAINT PK_ProjectSkills PRIMARY KEY (ProjectId, SkillId)
    );
END;

IF OBJECT_ID(N'dbo.Follows', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Follows (
        FollowerId INT NOT NULL REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
        FolloweeId INT NOT NULL REFERENCES dbo.Users(UserId),
        CreatedAt  DATETIME2 NOT NULL CONSTRAINT DF_Follows_CreatedAt DEFAULT SYSUTCDATETIME(),
        CONSTRAINT PK_Follows PRIMARY KEY (FollowerId, FolloweeId),
        CONSTRAINT CK_Follows_DifferentUsers CHECK (FollowerId <> FolloweeId)
    );
END;

IF OBJECT_ID(N'dbo.ProjectLikes', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ProjectLikes (
        ProjectId INT NOT NULL REFERENCES dbo.Projects(ProjectId) ON DELETE CASCADE,
        UserId    INT NOT NULL REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
        CreatedAt DATETIME2 NOT NULL CONSTRAINT DF_ProjectLikes_CreatedAt DEFAULT SYSUTCDATETIME(),
        CONSTRAINT PK_ProjectLikes PRIMARY KEY (ProjectId, UserId)
    );
END;

IF OBJECT_ID(N'dbo.ProjectBookmarks', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ProjectBookmarks (
        ProjectId INT NOT NULL REFERENCES dbo.Projects(ProjectId) ON DELETE CASCADE,
        UserId    INT NOT NULL REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
        CreatedAt DATETIME2 NOT NULL CONSTRAINT DF_ProjectBookmarks_CreatedAt DEFAULT SYSUTCDATETIME(),
        CONSTRAINT PK_ProjectBookmarks PRIMARY KEY (ProjectId, UserId)
    );
END;

IF OBJECT_ID(N'dbo.ProjectComments', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ProjectComments (
        CommentId INT IDENTITY(1,1) PRIMARY KEY,
        ProjectId INT NOT NULL REFERENCES dbo.Projects(ProjectId) ON DELETE CASCADE,
        UserId    INT NOT NULL REFERENCES dbo.Users(UserId),
        Content   NVARCHAR(2000) NOT NULL,
        CreatedAt DATETIME2 NOT NULL CONSTRAINT DF_ProjectComments_CreatedAt DEFAULT SYSUTCDATETIME()
    );
END;

IF OBJECT_ID(N'dbo.Messages', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Messages (
        MessageId  BIGINT IDENTITY(1,1) PRIMARY KEY,
        SenderId   INT NOT NULL REFERENCES dbo.Users(UserId),
        ReceiverId INT NOT NULL REFERENCES dbo.Users(UserId),
        Content    NVARCHAR(2000) NOT NULL,
        IsRead     BIT NOT NULL CONSTRAINT DF_Messages_IsRead DEFAULT 0,
        SentAt     DATETIME2 NOT NULL CONSTRAINT DF_Messages_SentAt DEFAULT SYSUTCDATETIME(),
        CONSTRAINT CK_Messages_DifferentUsers CHECK (SenderId <> ReceiverId)
    );
END;

IF OBJECT_ID(N'dbo.InterviewInvitations', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.InterviewInvitations (
        InvitationId INT IDENTITY(1,1) PRIMARY KEY,
        RecruiterId  INT NOT NULL REFERENCES dbo.RecruiterProfiles(UserId),
        CreatorId    INT NOT NULL REFERENCES dbo.CreatorProfiles(UserId),
        ProjectId    INT NULL REFERENCES dbo.Projects(ProjectId) ON DELETE SET NULL,
        ScheduledAt  DATETIME2 NULL,
        Location     NVARCHAR(300) NULL,
        SalaryOffer  NVARCHAR(100) NULL,
        Note         NVARCHAR(2000) NULL,
        Status       VARCHAR(20) NOT NULL
                     CONSTRAINT DF_InterviewInvitations_Status DEFAULT 'Pending'
                     CONSTRAINT CK_InterviewInvitations_Status
                         CHECK (Status IN ('Pending', 'Accepted', 'Declined', 'Proposed', 'Cancelled')),
        CreatedAt    DATETIME2 NOT NULL CONSTRAINT DF_InterviewInvitations_CreatedAt DEFAULT SYSUTCDATETIME()
    );
END;

IF OBJECT_ID(N'dbo.ProjectReviews', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.ProjectReviews (
        ReviewId   INT IDENTITY(1,1) PRIMARY KEY,
        ProjectId  INT NOT NULL REFERENCES dbo.Projects(ProjectId) ON DELETE CASCADE,
        ReviewerId INT NOT NULL REFERENCES dbo.Users(UserId),
        Rating     TINYINT NOT NULL CONSTRAINT CK_ProjectReviews_Rating CHECK (Rating BETWEEN 1 AND 5),
        Content    NVARCHAR(2000) NULL,
        CreatedAt  DATETIME2 NOT NULL CONSTRAINT DF_ProjectReviews_CreatedAt DEFAULT SYSUTCDATETIME(),
        CONSTRAINT UQ_ProjectReviews_Project_Reviewer UNIQUE (ProjectId, ReviewerId)
    );
END;

IF OBJECT_ID(N'dbo.Notifications', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Notifications (
        NotificationId INT IDENTITY(1,1) PRIMARY KEY,
        UserId          INT NOT NULL REFERENCES dbo.Users(UserId) ON DELETE CASCADE,
        Title           NVARCHAR(150) NOT NULL,
        Body            NVARCHAR(500) NULL,
        Type            VARCHAR(30) NULL,
        ReferenceId     INT NULL,
        IsRead          BIT NOT NULL CONSTRAINT DF_Notifications_IsRead DEFAULT 0,
        CreatedAt       DATETIME2 NOT NULL CONSTRAINT DF_Notifications_CreatedAt DEFAULT SYSUTCDATETIME()
    );
END;
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.Projects') AND name = N'IX_Projects_Status_CreatedAt')
    CREATE INDEX IX_Projects_Status_CreatedAt ON dbo.Projects(Status, CreatedAt DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.Projects') AND name = N'IX_Projects_Location')
    CREATE INDEX IX_Projects_Location ON dbo.Projects(Latitude, Longitude) WHERE Latitude IS NOT NULL AND Longitude IS NOT NULL;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.ProjectComments') AND name = N'IX_ProjectComments_Project_CreatedAt')
    CREATE INDEX IX_ProjectComments_Project_CreatedAt ON dbo.ProjectComments(ProjectId, CreatedAt DESC);
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.Messages') AND name = N'IX_Messages_Receiver_SentAt')
    CREATE INDEX IX_Messages_Receiver_SentAt ON dbo.Messages(ReceiverId, SentAt DESC);
GO

SET XACT_ABORT ON;
BEGIN TRANSACTION;

INSERT INTO dbo.Users (Email, FullName, Role)
SELECT seed.Email, seed.FullName, seed.Role
FROM (VALUES
    (N'quoc.le@devspot.demo', N'Lê Anh Quốc', 'Creator'),
    (N'tuan.kiet@devspot.demo', N'Nguyễn Tuấn Kiệt', 'Creator'),
    (N'mai.lan@devspot.demo', N'Trần Mai Lan', 'Creator'),
    (N'minh.tran@nexusai.demo', N'Trần Minh', 'Recruiter'),
    (N'anh.nguyen@devspot.demo', N'Nguyễn Hoàng Anh', 'Creator'),
    (N'gia.han@devspot.demo', N'Trần Gia Hân', 'Creator'),
    (N'pham.minh.an@devspot.demo', N'Phạm Minh An', 'Creator'),
    (N'hoang.duc.nam@devspot.demo', N'Hoàng Đức Nam', 'Creator'),
    (N'vu.phuong.thao@devspot.demo', N'Vũ Phương Thảo', 'Creator'),
    (N'dang.quoc.bao@devspot.demo', N'Đặng Quốc Bảo', 'Creator'),
    (N'bui.khanh.linh@devspot.demo', N'Bùi Khánh Linh', 'Creator'),
    -- Additional Creators for demo
    (N'nguyen.quang.huy@devspot.demo', N'Nguyễn Quang Huy', 'Creator'),
    (N'le.thu.ha@devspot.demo', N'Lê Thu Hà', 'Creator'),
    (N'vo.thanh.dat@devspot.demo', N'Võ Thành Đạt', 'Creator'),
    (N'tran.ngoc.tram@devspot.demo', N'Trần Ngọc Trâm', 'Creator'),
    (N'do.minh.quan@devspot.demo', N'Đỗ Minh Quân', 'Creator'),
    (N'phan.hoai.nam@devspot.demo', N'Phan Hoài Nam', 'Creator'),
    (N'truong.my.duyen@devspot.demo', N'Trương Mỹ Duyên', 'Creator'),
    (N'huynh.tan.phat@devspot.demo', N'Huỳnh Tấn Phát', 'Creator'),
    (N'ngo.bao.chau@devspot.demo', N'Ngô Bảo Châu', 'Creator'),
    (N'ly.gia.huy@devspot.demo', N'Lý Gia Huy', 'Creator'),
    -- Additional Recruiters for demo
    (N'huong.nguyen@fptsoft.demo', N'Nguyễn Thu Hương', 'Recruiter'),
    (N'khoa.le@enouvo.demo', N'Lê Đăng Khoa', 'Recruiter'),
    (N'thao.vo@bap.demo', N'Võ Thanh Thảo', 'Recruiter'),
    (N'duy.pham@mgm.demo', N'Phạm Khánh Duy', 'Recruiter'),
    (N'linh.do@viettel.demo', N'Đỗ Thùy Linh', 'Recruiter')
) AS seed(Email, FullName, Role)
WHERE NOT EXISTS (SELECT 1 FROM dbo.Users u WHERE u.Email = seed.Email);

UPDATE u
SET PasswordHash = CONVERT(VARBINARY(256), seed.EncodedHash)
FROM dbo.Users u
JOIN (VALUES
    (N'quoc.le@devspot.demo', 'pbkdf2_sha256$600000$taOGWQtigNxFJD7uqU5I5g==$4FxC//nXqhWKqoN0JAid/m0+KBf+vDx0yFDHEMDFNqU='),
    (N'tuan.kiet@devspot.demo', 'pbkdf2_sha256$600000$CKDGmZBbVM5KDy0x54J/gA==$lDR3F3AnG+pufyY2h+xU+1zddyY/o92quBpWP6M4HYs='),
    (N'mai.lan@devspot.demo', 'pbkdf2_sha256$600000$TOmpq1GAI9Wt/UGcRI5LiA==$zHrOfSJ0D8o5shDEHu4RphCBRCMjEJU29GGQ2Xbwa6Q='),
    (N'minh.tran@nexusai.demo', 'pbkdf2_sha256$600000$gkq2YbsuuA7VMh7K+CWIRA==$jBjzSsCLjLCHBM9ruRJWjZzdXRsXlR7iDQsArpQi0e0='),
    (N'anh.nguyen@devspot.demo', 'pbkdf2_sha256$600000$Nonrabm5tNchGwdXpi/3eg==$4gKUq16nB1uc1r34DG/k0SacoiWKTSI0QykN/pTQRPs=')
) AS seed(Email, EncodedHash) ON seed.Email = u.Email
WHERE u.PasswordHash IS NULL;

-- Ensure all remaining demo accounts can also log in with DevSpotDemo@2026!
UPDATE dbo.Users
SET PasswordHash = CONVERT(VARBINARY(256), 'pbkdf2_sha256$600000$taOGWQtigNxFJD7uqU5I5g==$4FxC//nXqhWKqoN0JAid/m0+KBf+vDx0yFDHEMDFNqU=')
WHERE PasswordHash IS NULL
  AND Email LIKE N'%.demo';

INSERT INTO dbo.CreatorProfiles
    (UserId, Username, Headline, Bio, School, Major, Location, Latitude, Longitude, GithubUrl, PortfolioUrl, OpenToWork, LocationPrivacy)
SELECT u.UserId, seed.Username, seed.Headline, seed.Bio, seed.School, seed.Major,
       seed.Location, seed.Latitude, seed.Longitude, seed.GithubUrl, seed.PortfolioUrl, seed.OpenToWork, seed.LocationPrivacy
FROM (VALUES
    (N'quoc.le@devspot.demo', N'QuocDev', N'Full-stack & Mobile Developer',
     N'Xây dựng hệ sinh thái bản đồ vị trí cho sinh viên IT. Đang phát triển ứng dụng DevSpot.',
     N'ĐH Sư phạm Kỹ thuật Đà Nẵng', N'Công nghệ thông tin', N'Hải Châu, Đà Nẵng', 16.075900, 108.153400,
     N'https://github.com/quocdev', N'https://quocdev.devspot.demo', 1, 'Exact'),
    (N'tuan.kiet@devspot.demo', N'TuanKiet', N'IoT & Edge AI Developer',
     N'Thích kết hợp thiết bị IoT, machine learning và các sản phẩm phục vụ cộng đồng.',
     N'ĐH Bách khoa Đà Nẵng', N'Kỹ thuật máy tính', N'Liên Chiểu, Đà Nẵng', 16.073200, 108.149800,
     N'https://github.com/tuan-kiet', N'https://tuankiet.devspot.demo', 1, 'Exact'),
    (N'mai.lan@devspot.demo', N'MaiLan', N'Android Developer',
     N'Phát triển ứng dụng di động và giải pháp số cho khuôn viên đại học.',
     N'ĐH Sư phạm Kỹ thuật Đà Nẵng', N'Công nghệ phần mềm', N'Hải Châu, Đà Nẵng', 16.078100, 108.213200,
     N'https://github.com/mai-lan', N'https://mailan.devspot.demo', 1, 'Exact'),
    (N'anh.nguyen@devspot.demo', N'HoangAnh', N'Backend Developer',
     N'Quan tâm đến API, dữ liệu không gian và hệ thống có khả năng mở rộng.',
     N'ĐH Bách khoa Đà Nẵng', N'Công nghệ thông tin', N'Hải Châu, Đà Nẵng', 16.047100, 108.220800,
     N'https://github.com/hoanganh', N'https://hoanganh.devspot.demo', 1, 'Area'),
    (N'gia.han@devspot.demo', N'GiaHan', N'Sinh viên Software Engineering',
     N'Xây dựng giải pháp IoT cho khuôn viên thông minh và hệ thống cảm biến.',
     N'Đại học Duy Tân', N'Kỹ thuật phần mềm', N'Thanh Khê, Đà Nẵng', 16.059500, 108.211000,
     N'https://github.com/gia-han', N'https://giahan.devspot.demo', 1, 'Exact'),
    (N'pham.minh.an@devspot.demo', N'PhamMinhAn', N'AI/ML Developer',
     N'Quan tâm đến machine learning, xử lý ngôn ngữ và sản phẩm AI hữu ích.',
     N'Đại học Bách khoa Đà Nẵng', N'Công nghệ thông tin', N'Liên Chiểu, Đà Nẵng', 16.076200, 108.146500,
     N'https://github.com/minh-an', N'https://minhan.devspot.demo', 1, 'Exact'),
    (N'hoang.duc.nam@devspot.demo', N'HoangDucNam', N'Embedded Systems Engineer',
     N'Chuyên về vi điều khiển, mạng cảm biến không dây LoRaWAN và hệ thống năng lượng xanh.',
     N'Đại học Bách khoa Đà Nẵng', N'Kỹ thuật máy tính', N'Liên Chiểu, Đà Nẵng', 16.070500, 108.152500,
     N'https://github.com/duc-nam', N'https://ducnam.devspot.demo', 1, 'Exact'),
    (N'vu.phuong.thao@devspot.demo', N'VuPhuongThao', N'Full-Stack Web Developer',
     N'Yêu thích xây dựng Web App hiện đại, giao diện mượt mà và kết nối API nhanh chóng.',
     N'ĐH Sư phạm Kỹ thuật Đà Nẵng', N'Công nghệ thông tin', N'Hải Châu, Đà Nẵng', 16.077200, 108.214500,
     N'https://github.com/phuong-thao', N'https://phuongthao.devspot.demo', 1, 'Exact'),
    (N'dang.quoc.bao@devspot.demo', N'DangQuocBao', N'Game & AR/VR Developer',
     N'Phát triển các trải nghiệm tương tác thực tế ảo tăng cường trên di động.',
     N'Đại học FPT Đà Nẵng', N'Phát triển phần mềm', N'Ngũ Hành Sơn, Đà Nẵng', 15.968900, 108.260800,
     N'https://github.com/quoc-bao', N'https://quocbao.devspot.demo', 1, 'Exact'),
    (N'bui.khanh.linh@devspot.demo', N'BuiKhanhLinh', N'Mobile & Cloud Developer',
     N'Xây dựng ứng dụng đa nền tảng kết hợp hệ thống điện toán đám mây cho sinh viên.',
     N'ĐH CNTT & TT Việt - Hàn (VKU)', N'Công nghệ thông tin', N'Ngũ Hành Sơn, Đà Nẵng', 15.975200, 108.253200,
     N'https://github.com/khanh-linh', N'https://khanhlinh.devspot.demo', 1, 'Exact'),
    (N'nguyen.quang.huy@devspot.demo', N'QuangHuyDev', N'Flutter & Firebase Developer',
     N'Đam mê xây dựng ứng dụng đa nền tảng tối ưu hiệu năng cho người dùng Việt.',
     N'ĐH CNTT & TT Việt - Hàn (VKU)', N'Kỹ thuật phần mềm', N'Hòa Quý, Ngũ Hành Sơn', 15.978400, 108.248500,
     N'https://github.com/quanghuy-dev', N'https://quanghuy.devspot.demo', 1, 'Exact'),
    (N'le.thu.ha@devspot.demo', N'ThuHaUX', N'UI/UX Designer & Frontend Dev',
     N'Kết hợp tư duy thiết kế sản phẩm và React/TypeScript để tạo ra trải nghiệm trực quan.',
     N'Đại học Duy Tân', N'Thiết kế đồ họa & Web', N'Hải Châu, Đà Nẵng', 16.062800, 108.223100,
     N'https://github.com/thuha-ux', N'https://thuha.devspot.demo', 1, 'Exact'),
    (N'vo.thanh.dat@devspot.demo', N'ThanhDatGo', N'Backend & DevOps Engineer',
     N'Xây dựng microservices với Go, Docker và triển khai hệ thống chịu tải cao.',
     N'ĐH Bách khoa Đà Nẵng', N'Khoa học máy tính', N'Liên Chiểu, Đà Nẵng', 16.082500, 108.158200,
     N'https://github.com/thanhdat-go', N'https://thanhdat.devspot.demo', 1, 'Exact'),
    (N'tran.ngoc.tram@devspot.demo', N'NgocTramAI', N'Computer Vision Researcher',
     N'Nghiên cứu nhận diện hình ảnh thời gian thực cho giao thông thông minh và y tế.',
     N'Đại học FPT Đà Nẵng', N'Trí tuệ nhân tạo', N'FPT City, Ngũ Hành Sơn', 15.971500, 108.263400,
     N'https://github.com/ngoctram-ai', N'https://ngoctram.devspot.demo', 1, 'Exact'),
    (N'do.minh.quan@devspot.demo', N'MinhQuanMobile', N'iOS & Kotlin Multiplatform Dev',
     N'Tập trung vào trải nghiệm di động native mượt mà, offline-first và bảo mật.',
     N'ĐH Sư phạm Đà Nẵng', N'Công nghệ thông tin', N'Liên Chiểu, Đà Nẵng', 16.061900, 108.159600,
     N'https://github.com/minhquan-mobile', N'https://minhquan.devspot.demo', 1, 'Exact'),
    (N'phan.hoai.nam@devspot.demo', N'HoaiNamSec', N'Security & Cloud Developer',
     N'Quan tâm đến bảo mật ứng dụng web, pentest cơ bản và kiến trúc cloud trên AWS.',
     N'ĐH CNTT & TT Việt - Hàn (VKU)', N'An toàn thông tin', N'Ngũ Hành Sơn, Đà Nẵng', 15.981000, 108.256500,
     N'https://github.com/hoainam-sec', N'https://hoainam.devspot.demo', 1, 'Exact'),
    (N'truong.my.duyen@devspot.demo', N'MyDuyenData', N'Data Analyst & BI Developer',
     N'Trực quan hóa dữ liệu du lịch và thương mại điện tử Đà Nẵng bằng Python và SQL.',
     N'ĐH Kinh tế Đà Nẵng', N'Hệ thống thông tin quản lý', N'Ngũ Hành Sơn, Đà Nẵng', 16.047900, 108.241200,
     N'https://github.com/myduyen-data', N'https://myduyen.devspot.demo', 1, 'Exact'),
    (N'huynh.tan.phat@devspot.demo', N'TanPhatUnity', N'Unity 3D & Indie Game Dev',
     N'Tạo game 2D/3D mang đậm văn hóa miền Trung và trải nghiệm multiplayer nhẹ.',
     N'Cao đẳng FPT Polytechnic Đà Nẵng', N'Lập trình Game', N'Liên Chiểu, Đà Nẵng', 16.075500, 108.169900,
     N'https://github.com/tanphat-unity', N'https://tanphat.devspot.demo', 1, 'Exact'),
    (N'ngo.bao.chau@devspot.demo', N'BaoChauWeb', N'Next.js & Spring Boot Developer',
     N'Phát triển nền tảng SaaS giáo dục và công cụ cộng tác nhóm cho sinh viên.',
     N'ĐH Sư phạm Kỹ thuật Đà Nẵng', N'Công nghệ thông tin', N'Sơn Trà, Đà Nẵng', 16.071800, 108.234500,
     N'https://github.com/baochau-web', N'https://baochau.devspot.demo', 1, 'Exact'),
    (N'ly.gia.huy@devspot.demo', N'GiaHuyIoT', N'Robotics & Smart Agriculture Dev',
     N'Thiết kế hệ thống tưới tiêu tự động ESP32 và giám sát nông nghiệp thông minh.',
     N'ĐH Bách khoa Đà Nẵng', N'Kỹ thuật điều khiển & Tự động hóa', N'Cẩm Lệ, Đà Nẵng', 16.021500, 108.198400,
     N'https://github.com/giahuy-iot', N'https://giahuy.devspot.demo', 1, 'Exact')
) AS seed(Email, Username, Headline, Bio, School, Major, Location, Latitude, Longitude, GithubUrl, PortfolioUrl, OpenToWork, LocationPrivacy)
JOIN dbo.Users u ON u.Email = seed.Email
WHERE NOT EXISTS (SELECT 1 FROM dbo.CreatorProfiles p WHERE p.UserId = u.UserId);

INSERT INTO dbo.Companies (CompanyName, Description, Website, Address, Latitude, Longitude, CompanySize)
SELECT seed.CompanyName, seed.Description, seed.Website, seed.Address, seed.Latitude, seed.Longitude, seed.CompanySize
FROM (VALUES
    (N'Nexus AI Labs', N'Phòng nghiên cứu và phát triển AI, IoT tại Đà Nẵng.',
     N'https://example.com/nexus-ai', N'Khu Công Nghệ Cao, Đà Nẵng', 15.999500, 108.259100, N'50-100'),
    (N'DevSpot Community', N'Cộng đồng sinh viên và nhà phát triển địa phương.',
     N'https://example.com/devspot', N'Hải Châu, Đà Nẵng', 16.061200, 108.219900, N'1-10'),
    (N'FPT Software Đà Nẵng', N'Trung tâm phát triển phần mềm toàn cầu tại FPT Complex Đà Nẵng, tuyển dụng thực tập sinh quanh năm.',
     N'https://fptsoftware.com', N'FPT Complex, Nam Kỳ Khởi Nghĩa, Ngũ Hành Sơn, Đà Nẵng', 15.978800, 108.262100, N'1000+'),
    (N'Enouvo IT Solutions', N'Công ty sản phẩm và gia công phần mềm tập trung vào Mobile, Web và UI/UX tại Đà Nẵng.',
     N'https://enouvo.com', N'15 Tạ Mỹ Duật, Sơn Trà, Đà Nẵng', 16.068400, 108.238900, N'100-250'),
    (N'BAP Software Đà Nẵng', N'Doanh nghiệp công nghệ mạnh về AI, Blockchain, SAP và ứng dụng doanh nghiệp.',
     N'https://bap-software.net', N'81 Quang Trung, Hải Châu, Đà Nẵng', 16.074800, 108.219600, N'250-500'),
    (N'MGM Technology Partners Vietnam', N'Công ty phần mềm Đức chuyên xây dựng hệ thống doanh nghiệp chất lượng cao tại Đà Nẵng.',
     N'https://mgm-tp.com', N'7 Phan Châu Trinh, Hải Châu, Đà Nẵng', 16.070200, 108.221500, N'250-500'),
    (N'Viettel Software Đà Nẵng', N'Đơn vị phát triển giải pháp chuyển đổi số, Cloud và Viễn thông khu vực miền Trung.',
     N'https://viettelsoftware.com', N'Đường 2 Tháng 9, Hải Châu, Đà Nẵng', 16.046200, 108.223800, N'500-1000')
) AS seed(CompanyName, Description, Website, Address, Latitude, Longitude, CompanySize)
WHERE NOT EXISTS (SELECT 1 FROM dbo.Companies c WHERE c.CompanyName = seed.CompanyName);

INSERT INTO dbo.RecruiterProfiles (UserId, CompanyId, Position)
SELECT u.UserId, c.CompanyId, seed.Position
FROM (VALUES
    (N'minh.tran@nexusai.demo', N'Nexus AI Labs', N'Talent Partner'),
    (N'huong.nguyen@fptsoft.demo', N'FPT Software Đà Nẵng', N'Campus Recruiter'),
    (N'khoa.le@enouvo.demo', N'Enouvo IT Solutions', N'Senior Tech Recruiter'),
    (N'thao.vo@bap.demo', N'BAP Software Đà Nẵng', N'HR Business Partner'),
    (N'duy.pham@mgm.demo', N'MGM Technology Partners Vietnam', N'Engineering Manager'),
    (N'linh.do@viettel.demo', N'Viettel Software Đà Nẵng', N'IT Talent Acquisition')
) AS seed(Email, CompanyName, Position)
JOIN dbo.Users u ON u.Email = seed.Email
JOIN dbo.Companies c ON c.CompanyName = seed.CompanyName
WHERE NOT EXISTS (SELECT 1 FROM dbo.RecruiterProfiles rp WHERE rp.UserId = u.UserId);

INSERT INTO dbo.Skills (SkillName)
SELECT seed.SkillName
FROM (VALUES
    (N'Kotlin'), (N'Android'), (N'ASP.NET Core'), (N'SQL Server'), (N'OSMDroid'),
    (N'Python'), (N'TensorFlow Lite'), (N'MQTT'), (N'C++'), (N'IoT'),
    (N'Java'), (N'Figma'), (N'Firebase'), (N'React'),
    (N'Flutter'), (N'Dart'), (N'Swift'), (N'TypeScript'), (N'Node.js'),
    (N'Next.js'), (N'Spring Boot'), (N'Go'), (N'Docker'), (N'AWS'),
    (N'PostgreSQL'), (N'MongoDB'), (N'Unity'), (N'ARCore'), (N'PyTorch'),
    (N'UI/UX'), (N'LoRaWAN'), (N'ESP32'), (N'Jetpack Compose')
) AS seed(SkillName)
WHERE NOT EXISTS (SELECT 1 FROM dbo.Skills s WHERE s.SkillName = seed.SkillName);

INSERT INTO dbo.Projects
    (CreatorId, Title, Tagline, Description, RepositoryUrl, DemoUrl, Location, Latitude, Longitude, LocationPrivacy, Status, CreatedAt)
SELECT cp.UserId, seed.Title, seed.Tagline, seed.Description, seed.RepositoryUrl, seed.DemoUrl,
       seed.Location, seed.Latitude, seed.Longitude, seed.LocationPrivacy, seed.Status,
       DATEADD(HOUR, -seed.HoursAgo, SYSUTCDATETIME())
FROM (VALUES
    (N'quoc.le@devspot.demo', N'DevSpot Location-Based Hub',
     N'Kết nối Creator và nhà tuyển dụng bằng bản đồ dự án.',
     N'Nền tảng portfolio theo vị trí, cho phép khám phá dự án và Creator quanh các trường đại học tại Đà Nẵng.',
     N'https://github.com/quocdev/devspot', N'https://example.com/devspot-demo',
     N'UTE Đà Nẵng', 16.075900, 108.153400, 'Exact', 'Published', 4),
    (N'quoc.le@devspot.demo', N'Danang Bus Live Tracker',
     N'Theo dõi xe buýt Đà Nẵng thời gian thực trên OSMDroid.',
     N'Ứng dụng Android dự đoán thời gian xe buýt đến trạm bằng dữ liệu GPS và thông báo điểm dừng gần nhất cho sinh viên.',
     N'https://github.com/quocdev/danang-bus-tracker', N'https://example.com/danang-bus-demo',
     N'Hải Châu, Đà Nẵng', 16.067800, 108.216400, 'Exact', 'Published', 36),
    (N'quoc.le@devspot.demo', N'DevSpot Code Review Bot',
     N'Tự động tóm tắt Pull Request cho nhóm đồ án sinh viên.',
     N'Công cụ nhỏ tích hợp GitHub Webhook để kiểm tra quy chuẩn code và gợi ý cải tiến trước khi nộp đồ án.',
     N'https://github.com/quocdev/pr-review-bot', N'https://example.com/pr-bot-demo',
     N'UTE Đà Nẵng', 16.076400, 108.154100, 'Area', 'Draft', 12),
    (N'tuan.kiet@devspot.demo', N'Cybersafe IoT / Edge AI',
     N'Phát hiện bất thường ngay trên thiết bị biên.',
     N'Mô hình Edge AI giám sát cảm biến IoT, tối ưu khả năng phản hồi và giảm dữ liệu gửi lên cloud.',
     N'https://github.com/tuan-kiet/cybersafe-iot', N'https://example.com/cybersafe-demo',
     N'ĐH Bách khoa Đà Nẵng', 16.073200, 108.149800, 'Exact', 'Published', 8),
    (N'tuan.kiet@devspot.demo', N'FloodAlert Han River',
     N'Cảnh báo ngập cục bộ theo tuyến đường bằng cảm biến siêu âm.',
     N'Mạng nút cảm biến mực nước kết hợp ESP32 và bản đồ nhiệt giúp người dân Đà Nẵng tránh điểm ngập khi mưa lớn.',
     N'https://github.com/tuan-kiet/flood-alert-danang', N'https://example.com/flood-alert-demo',
     N'Liên Chiểu, Đà Nẵng', 16.069400, 108.155800, 'Exact', 'Published', 60),
    (N'mai.lan@devspot.demo', N'Smart Campus Monitor',
     N'Theo dõi môi trường khuôn viên theo thời gian thực.',
     N'Ứng dụng Android hiển thị dữ liệu cảm biến MQTT và cảnh báo chất lượng không khí trong giảng đường.',
     N'https://github.com/mai-lan/smart-campus', N'https://example.com/campus-demo',
     N'UTE Đà Nẵng', 16.078100, 108.213200, 'Exact', 'Published', 14),
    (N'mai.lan@devspot.demo', N'UniSchedule Compose',
     N'Lịch học và nhắc bài tập thông minh bằng Jetpack Compose.',
     N'Đồng bộ thời khóa biểu sinh viên, đếm ngược deadline đồ án và hỗ trợ widget màn hình chính Android.',
     N'https://github.com/mai-lan/unischedule-compose', N'https://example.com/unischedule-demo',
     N'Hải Châu, Đà Nẵng', 16.074100, 108.210500, 'Exact', 'Published', 72),
    (N'anh.nguyen@devspot.demo', N'DevSpot Geo Radar',
     N'Khám phá Creator và dự án theo bán kính.',
     N'API tìm kiếm dự án theo kỹ năng và tọa độ địa lý, hỗ trợ bản đồ cộng đồng và bộ lọc nhanh.',
     N'https://github.com/hoanganh/geo-radar', N'https://example.com/radar-demo',
     N'Hải Châu, Đà Nẵng', 16.047100, 108.220800, 'Exact', 'Published', 18),
    (N'anh.nguyen@devspot.demo', N'SQL Query Visualizer API',
     N'Phân tích execution plan SQL Server trực quan cho sinh viên.',
     N'Dịch vụ ASP.NET Core đọc kế hoạch thực thi truy vấn và đề xuất chỉ mục phù hợp cho đồ án cơ sở dữ liệu.',
     N'https://github.com/hoanganh/sql-visualizer', N'https://example.com/sql-viz-demo',
     N'Hải Châu, Đà Nẵng', 16.051200, 108.217500, 'Area', 'Published', 96),
    (N'gia.han@devspot.demo', N'Smart Campus Monitor',
     N'Theo dõi môi trường khuôn viên theo thời gian thực.',
     N'Ứng dụng Android hiển thị dữ liệu cảm biến MQTT và cảnh báo chất lượng không khí tại khu vực Đại học Duy Tân.',
     N'https://github.com/gia-han/smart-campus', N'https://example.com/campus-monitor-demo',
     N'Đại học Duy Tân, Đà Nẵng', 16.059500, 108.211000, 'Exact', 'Published', 22),
    (N'gia.han@devspot.demo', N'StudyRoom Seat Finder',
     N'Kiểm tra chỗ trống thư viện và phòng tự học theo thời gian thực.',
     N'Kết hợp cảm biến hồng ngoại và ứng dụng di động giúp sinh viên tìm bàn học trống nhanh chóng mùa thi.',
     N'https://github.com/gia-han/studyroom-finder', N'https://example.com/studyroom-demo',
     N'Thanh Khê, Đà Nẵng', 16.063100, 108.204400, 'Exact', 'Published', 110),
    (N'pham.minh.an@devspot.demo', N'AI Mentor Mini',
     N'Trợ lý AI giúp sinh viên tìm lộ trình học phù hợp.',
     N'Ứng dụng mẫu sử dụng mô hình AI để đề xuất lộ trình học, dự án thực hành và tài liệu tham khảo theo mục tiêu nghề nghiệp.',
     N'https://github.com/minh-an/ai-mentor-mini', N'https://example.com/ai-mentor-demo',
     N'ĐH Bách khoa Đà Nẵng', 16.076200, 108.146500, 'Exact', 'Published', 26),
    (N'pham.minh.an@devspot.demo', N'VietCV ATS Scorer',
     N'Chấm điểm CV IT tiếng Việt và gợi ý từ khóa tuyển dụng.',
     N'Mô hình NLP phân tích CV sinh viên, đối chiếu JD vị trí thực tập và chỉ ra kỹ năng còn thiếu.',
     N'https://github.com/minh-an/vietcv-ats', N'https://example.com/vietcv-demo',
     N'Liên Chiểu, Đà Nẵng', 16.080100, 108.151200, 'Exact', 'Published', 120),
    (N'hoang.duc.nam@devspot.demo', N'EcoWaste Sensor System',
     N'Giám sát thùng rác thông minh bằng cảm biến LoRaWAN.',
     N'Hệ thống nhúng theo dõi dung lượng thùng rác và gửi trạng thái về dashboard để tối ưu lộ trình thu gom.',
     N'https://github.com/duc-nam/ecowaste-sensor', N'https://example.com/ecowaste-demo',
     N'Liên Chiểu, Đà Nẵng', 16.070500, 108.152500, 'Exact', 'Published', 30),
    (N'vu.phuong.thao@devspot.demo', N'Student Career Matching AI',
     N'Đề xuất cơ hội thực tập theo kỹ năng sinh viên.',
     N'Web app phân tích hồ sơ kỹ năng và gợi ý công việc thực tập phù hợp tại các công ty phần mềm Đà Nẵng.',
     N'https://github.com/phuong-thao/career-matching', N'https://example.com/career-matching-demo',
     N'Hải Châu, Đà Nẵng', 16.077200, 108.214500, 'Exact', 'Published', 34),
    (N'dang.quoc.bao@devspot.demo', N'Augmented Campus Tour (AR)',
     N'Tham quan khuôn viên tương tác bằng AR.',
     N'Ứng dụng di động dùng ARCore để hiển thị các điểm tham quan, phòng lab và thông tin tuyển sinh trực tiếp trên camera.',
     N'https://github.com/quoc-bao/campus-tour-ar', N'https://example.com/campus-tour-demo',
     N'ĐH FPT Đà Nẵng', 15.968900, 108.260800, 'Exact', 'Published', 40),
    (N'bui.khanh.linh@devspot.demo', N'Automated Lab Booking System',
     N'Đăng ký và quản lý phòng thí nghiệm trực tuyến.',
     N'Hệ thống đa nền tảng giúp sinh viên VKU đặt lịch, điểm danh QR và theo dõi thiết bị phòng thí nghiệm.',
     N'https://github.com/khanh-linh/lab-booking', N'https://example.com/lab-booking-demo',
     N'ĐH Việt - Hàn (VKU)', 15.975200, 108.253200, 'Exact', 'Published', 44),
    -- New projects from the 10 new creators
    (N'nguyen.quang.huy@devspot.demo', N'Danang Local Eats Map',
     N'Bản đồ quán ăn sinh viên giá rẻ quanh các trường ĐH Đà Nẵng.',
     N'Ứng dụng Flutter + Firebase cho phép sinh viên ghim quán ngon, đánh giá giá cả và lọc theo khoảng cách.',
     N'https://github.com/quanghuy-dev/danang-eats', N'https://example.com/danang-eats-demo',
     N'Hòa Quý, Ngũ Hành Sơn', 15.978400, 108.248500, 'Exact', 'Published', 6),
    (N'nguyen.quang.huy@devspot.demo', N'SplitBill Roommate',
     N'Chia tiền trọ, điện nước và quỹ phòng nhanh gọn.',
     N'App Flutter hỗ trợ quét hóa đơn, chia chi phí tự động và xuất mã VietQR nhắc đóng tiền phòng.',
     N'https://github.com/quanghuy-dev/splitbill-roommate', N'https://example.com/splitbill-demo',
     N'Ngũ Hành Sơn, Đà Nẵng', 15.984200, 108.244100, 'Exact', 'Published', 84),
    (N'le.thu.ha@devspot.demo', N'DesignKit VN Components',
     N'Thư viện UI Component tối ưu cho sản phẩm tiếng Việt.',
     N'Bộ Figma Design System kết hợp React + TypeScript hỗ trợ typography tiếng Việt chuẩn và dark mode.',
     N'https://github.com/thuha-ux/designkit-vn', N'https://example.com/designkit-demo',
     N'Hải Châu, Đà Nẵng', 16.062800, 108.223100, 'Exact', 'Published', 10),
    (N'vo.thanh.dat@devspot.demo', N'MiniKube Deploy Dashboard',
     N'Triển khai đồ án Docker/Go chỉ với một cú nhấp chuột.',
     N'Bảng điều khiển gọn nhẹ giúp sinh viên theo dõi log container, CPU/RAM và tự động build từ GitHub.',
     N'https://github.com/thanhdat-go/minikube-dash', N'https://example.com/minikube-demo',
     N'Liên Chiểu, Đà Nẵng', 16.082500, 108.158200, 'Exact', 'Published', 16),
    (N'tran.ngoc.tram@devspot.demo', N'TrafficFlow Vision DN',
     N'Đếm lưu lượng giao thông cầu Rồng theo thời gian thực.',
     N'Mô hình PyTorch nhận diện phương tiện từ camera giao thông, ước lượng mật độ ùn tắc giờ cao điểm.',
     N'https://github.com/ngoctram-ai/trafficflow-dn', N'https://example.com/trafficflow-demo',
     N'FPT City, Ngũ Hành Sơn', 15.971500, 108.263400, 'Exact', 'Published', 20),
    (N'do.minh.quan@devspot.demo', N'FlashNote Offline KMP',
     N'Ghi chú bài giảng siêu nhanh dùng Kotlin Multiplatform.',
     N'Ứng dụng ghi chú markdown hỗ trợ đồng bộ cục bộ, tìm kiếm full-text và chạy mượt trên cả Android lẫn iOS.',
     N'https://github.com/minhquan-mobile/flashnote-kmp', N'https://example.com/flashnote-demo',
     N'ĐH Sư phạm Đà Nẵng', 16.061900, 108.159600, 'Exact', 'Published', 28),
    (N'phan.hoai.nam@devspot.demo', N'API Guard Scanner',
     N'Quét lỗ hổng cấu hình REST API cơ bản cho đồ án web.',
     N'Công cụ CLI và Web Dashboard kiểm tra CORS, rate limit, header bảo mật và phát hiện lộ key trong repo.',
     N'https://github.com/hoainam-sec/api-guard', N'https://example.com/api-guard-demo',
     N'Ngũ Hành Sơn, Đà Nẵng', 15.981000, 108.256500, 'Exact', 'Published', 48),
    (N'truong.my.duyen@devspot.demo', N'Danang Tourism Pulse BI',
     N'Phân tích xu hướng du lịch và khách sạn Đà Nẵng.',
     N'Dashboard trực quan hóa lượng khách theo mùa, đánh giá điểm đến và dự báo nhu cầu lưu trú bằng Python.',
     N'https://github.com/myduyen-data/tourism-pulse', N'https://example.com/tourism-pulse-demo',
     N'ĐH Kinh tế Đà Nẵng', 16.047900, 108.241200, 'Exact', 'Published', 52),
    (N'huynh.tan.phat@devspot.demo', N'Hoi An Lantern Quest 3D',
     N'Game phiêu lưu giải đố lấy cảm hứng từ phố cổ Hội An.',
     N'Game indie xây dựng bằng Unity 3D với cơ chế ánh sáng đèn lồng, âm thanh dân gian và bản đồ tương tác.',
     N'https://github.com/tanphat-unity/lantern-quest', N'https://example.com/lantern-quest-demo',
     N'Liên Chiểu, Đà Nẵng', 16.075500, 108.169900, 'Exact', 'Published', 56),
    (N'ngo.bao.chau@devspot.demo', N'TeamSync Capstone Hub',
     N'Quản lý tiến độ đồ án tốt nghiệp và chấm chéo nhóm.',
     N'Nền tảng Next.js + Spring Boot tích hợp bảng Kanban, theo dõi commit GitHub và xuất báo cáo tuần.',
     N'https://github.com/baochau-web/teamsync-hub', N'https://example.com/teamsync-demo',
     N'Sơn Trà, Đà Nẵng', 16.071800, 108.234500, 'Exact', 'Published', 64),
    (N'ly.gia.huy@devspot.demo', N'HydroGrow Smart Farm',
     N'Tưới thủy canh tự động điều khiển qua MQTT & ESP32.',
     N'Hệ thống đo độ ẩm, pH, EC dinh dưỡng theo thời gian thực và tự động điều chỉnh bơm cho vườn rau đô thị.',
     N'https://github.com/giahuy-iot/hydrogrow-farm', N'https://example.com/hydrogrow-demo',
     N'Cẩm Lệ, Đà Nẵng', 16.021500, 108.198400, 'Exact', 'Published', 68)
) AS seed(Email, Title, Tagline, Description, RepositoryUrl, DemoUrl, Location, Latitude, Longitude, LocationPrivacy, Status, HoursAgo)
JOIN dbo.CreatorProfiles cp
    ON cp.UserId = (SELECT u.UserId FROM dbo.Users u WHERE u.Email = seed.Email)
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.Projects p WHERE p.CreatorId = cp.UserId AND p.Title = seed.Title
);

INSERT INTO dbo.CreatorSkills (CreatorId, SkillId, Level)
SELECT cp.UserId, s.SkillId, seed.Level
FROM (VALUES
    (N'quoc.le@devspot.demo', N'Kotlin', 5),
    (N'quoc.le@devspot.demo', N'Android', 5),
    (N'quoc.le@devspot.demo', N'ASP.NET Core', 4),
    (N'quoc.le@devspot.demo', N'SQL Server', 4),
    (N'quoc.le@devspot.demo', N'OSMDroid', 4),
    (N'tuan.kiet@devspot.demo', N'C++', 4),
    (N'tuan.kiet@devspot.demo', N'IoT', 5),
    (N'tuan.kiet@devspot.demo', N'TensorFlow Lite', 4),
    (N'tuan.kiet@devspot.demo', N'ESP32', 5),
    (N'mai.lan@devspot.demo', N'Android', 5),
    (N'mai.lan@devspot.demo', N'Kotlin', 4),
    (N'mai.lan@devspot.demo', N'Jetpack Compose', 4),
    (N'mai.lan@devspot.demo', N'MQTT', 3),
    (N'anh.nguyen@devspot.demo', N'ASP.NET Core', 5),
    (N'anh.nguyen@devspot.demo', N'SQL Server', 5),
    (N'anh.nguyen@devspot.demo', N'OSMDroid', 3),
    (N'anh.nguyen@devspot.demo', N'Docker', 4),
    (N'gia.han@devspot.demo', N'Android', 4),
    (N'gia.han@devspot.demo', N'Java', 4),
    (N'gia.han@devspot.demo', N'MQTT', 4),
    (N'gia.han@devspot.demo', N'Firebase', 4),
    (N'pham.minh.an@devspot.demo', N'Python', 5),
    (N'pham.minh.an@devspot.demo', N'PyTorch', 4),
    (N'pham.minh.an@devspot.demo', N'TensorFlow Lite', 4),
    (N'hoang.duc.nam@devspot.demo', N'C++', 5),
    (N'hoang.duc.nam@devspot.demo', N'IoT', 5),
    (N'hoang.duc.nam@devspot.demo', N'LoRaWAN', 4),
    (N'hoang.duc.nam@devspot.demo', N'ESP32', 4),
    (N'vu.phuong.thao@devspot.demo', N'React', 5),
    (N'vu.phuong.thao@devspot.demo', N'TypeScript', 4),
    (N'vu.phuong.thao@devspot.demo', N'Node.js', 4),
    (N'vu.phuong.thao@devspot.demo', N'MongoDB', 4),
    (N'dang.quoc.bao@devspot.demo', N'Unity', 5),
    (N'dang.quoc.bao@devspot.demo', N'ARCore', 4),
    (N'dang.quoc.bao@devspot.demo', N'C++', 3),
    (N'bui.khanh.linh@devspot.demo', N'Flutter', 4),
    (N'bui.khanh.linh@devspot.demo', N'Firebase', 5),
    (N'bui.khanh.linh@devspot.demo', N'AWS', 4),
    (N'nguyen.quang.huy@devspot.demo', N'Flutter', 5),
    (N'nguyen.quang.huy@devspot.demo', N'Dart', 5),
    (N'nguyen.quang.huy@devspot.demo', N'Firebase', 4),
    (N'le.thu.ha@devspot.demo', N'Figma', 5),
    (N'le.thu.ha@devspot.demo', N'UI/UX', 5),
    (N'le.thu.ha@devspot.demo', N'React', 4),
    (N'le.thu.ha@devspot.demo', N'TypeScript', 4),
    (N'vo.thanh.dat@devspot.demo', N'Go', 5),
    (N'vo.thanh.dat@devspot.demo', N'Docker', 5),
    (N'vo.thanh.dat@devspot.demo', N'PostgreSQL', 4),
    (N'vo.thanh.dat@devspot.demo', N'AWS', 4),
    (N'tran.ngoc.tram@devspot.demo', N'Python', 5),
    (N'tran.ngoc.tram@devspot.demo', N'PyTorch', 5),
    (N'tran.ngoc.tram@devspot.demo', N'Docker', 3),
    (N'do.minh.quan@devspot.demo', N'Kotlin', 5),
    (N'do.minh.quan@devspot.demo', N'Swift', 4),
    (N'do.minh.quan@devspot.demo', N'Android', 4),
    (N'phan.hoai.nam@devspot.demo', N'Python', 4),
    (N'phan.hoai.nam@devspot.demo', N'AWS', 4),
    (N'phan.hoai.nam@devspot.demo', N'Node.js', 4),
    (N'truong.my.duyen@devspot.demo', N'Python', 4),
    (N'truong.my.duyen@devspot.demo', N'SQL Server', 5),
    (N'truong.my.duyen@devspot.demo', N'PostgreSQL', 4),
    (N'huynh.tan.phat@devspot.demo', N'Unity', 5),
    (N'huynh.tan.phat@devspot.demo', N'C++', 4),
    (N'huynh.tan.phat@devspot.demo', N'Figma', 3),
    (N'ngo.bao.chau@devspot.demo', N'Next.js', 5),
    (N'ngo.bao.chau@devspot.demo', N'Spring Boot', 4),
    (N'ngo.bao.chau@devspot.demo', N'TypeScript', 4),
    (N'ngo.bao.chau@devspot.demo', N'PostgreSQL', 4),
    (N'ly.gia.huy@devspot.demo', N'IoT', 5),
    (N'ly.gia.huy@devspot.demo', N'ESP32', 5),
    (N'ly.gia.huy@devspot.demo', N'MQTT', 4),
    (N'ly.gia.huy@devspot.demo', N'C++', 4)
) AS seed(Email, SkillName, Level)
JOIN dbo.Users u ON u.Email = seed.Email
JOIN dbo.CreatorProfiles cp ON cp.UserId = u.UserId
JOIN dbo.Skills s ON s.SkillName = seed.SkillName
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.CreatorSkills cs WHERE cs.CreatorId = cp.UserId AND cs.SkillId = s.SkillId
);

INSERT INTO dbo.ProjectSkills (ProjectId, SkillId)
SELECT p.ProjectId, s.SkillId
FROM (VALUES
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'Kotlin'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'OSMDroid'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'ASP.NET Core'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'SQL Server'),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'Kotlin'),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'Android'),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'OSMDroid'),
    (N'DevSpot Code Review Bot', N'quoc.le@devspot.demo', N'ASP.NET Core'),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'C++'),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'IoT'),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'TensorFlow Lite'),
    (N'FloodAlert Han River', N'tuan.kiet@devspot.demo', N'ESP32'),
    (N'FloodAlert Han River', N'tuan.kiet@devspot.demo', N'IoT'),
    (N'FloodAlert Han River', N'tuan.kiet@devspot.demo', N'MQTT'),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'Android'),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'MQTT'),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'Python'),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'Kotlin'),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'Jetpack Compose'),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'Android'),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'ASP.NET Core'),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'OSMDroid'),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'SQL Server'),
    (N'SQL Query Visualizer API', N'anh.nguyen@devspot.demo', N'ASP.NET Core'),
    (N'SQL Query Visualizer API', N'anh.nguyen@devspot.demo', N'SQL Server'),
    (N'SQL Query Visualizer API', N'anh.nguyen@devspot.demo', N'Docker'),
    (N'Smart Campus Monitor', N'gia.han@devspot.demo', N'Android'),
    (N'Smart Campus Monitor', N'gia.han@devspot.demo', N'MQTT'),
    (N'StudyRoom Seat Finder', N'gia.han@devspot.demo', N'Java'),
    (N'StudyRoom Seat Finder', N'gia.han@devspot.demo', N'Firebase'),
    (N'AI Mentor Mini', N'pham.minh.an@devspot.demo', N'Python'),
    (N'AI Mentor Mini', N'pham.minh.an@devspot.demo', N'PyTorch'),
    (N'VietCV ATS Scorer', N'pham.minh.an@devspot.demo', N'Python'),
    (N'VietCV ATS Scorer', N'pham.minh.an@devspot.demo', N'React'),
    (N'EcoWaste Sensor System', N'hoang.duc.nam@devspot.demo', N'LoRaWAN'),
    (N'EcoWaste Sensor System', N'hoang.duc.nam@devspot.demo', N'IoT'),
    (N'EcoWaste Sensor System', N'hoang.duc.nam@devspot.demo', N'C++'),
    (N'Student Career Matching AI', N'vu.phuong.thao@devspot.demo', N'React'),
    (N'Student Career Matching AI', N'vu.phuong.thao@devspot.demo', N'TypeScript'),
    (N'Student Career Matching AI', N'vu.phuong.thao@devspot.demo', N'Node.js'),
    (N'Augmented Campus Tour (AR)', N'dang.quoc.bao@devspot.demo', N'Unity'),
    (N'Augmented Campus Tour (AR)', N'dang.quoc.bao@devspot.demo', N'ARCore'),
    (N'Automated Lab Booking System', N'bui.khanh.linh@devspot.demo', N'Flutter'),
    (N'Automated Lab Booking System', N'bui.khanh.linh@devspot.demo', N'Firebase'),
    (N'Automated Lab Booking System', N'bui.khanh.linh@devspot.demo', N'AWS'),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'Flutter'),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'Dart'),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'Firebase'),
    (N'SplitBill Roommate', N'nguyen.quang.huy@devspot.demo', N'Flutter'),
    (N'SplitBill Roommate', N'nguyen.quang.huy@devspot.demo', N'Dart'),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'Figma'),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'UI/UX'),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'React'),
    (N'MiniKube Deploy Dashboard', N'vo.thanh.dat@devspot.demo', N'Go'),
    (N'MiniKube Deploy Dashboard', N'vo.thanh.dat@devspot.demo', N'Docker'),
    (N'MiniKube Deploy Dashboard', N'vo.thanh.dat@devspot.demo', N'PostgreSQL'),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'Python'),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'PyTorch'),
    (N'FlashNote Offline KMP', N'do.minh.quan@devspot.demo', N'Kotlin'),
    (N'FlashNote Offline KMP', N'do.minh.quan@devspot.demo', N'Swift'),
    (N'API Guard Scanner', N'phan.hoai.nam@devspot.demo', N'Node.js'),
    (N'API Guard Scanner', N'phan.hoai.nam@devspot.demo', N'AWS'),
    (N'Danang Tourism Pulse BI', N'truong.my.duyen@devspot.demo', N'Python'),
    (N'Danang Tourism Pulse BI', N'truong.my.duyen@devspot.demo', N'SQL Server'),
    (N'Hoi An Lantern Quest 3D', N'huynh.tan.phat@devspot.demo', N'Unity'),
    (N'Hoi An Lantern Quest 3D', N'huynh.tan.phat@devspot.demo', N'C++'),
    (N'TeamSync Capstone Hub', N'ngo.bao.chau@devspot.demo', N'Next.js'),
    (N'TeamSync Capstone Hub', N'ngo.bao.chau@devspot.demo', N'Spring Boot'),
    (N'TeamSync Capstone Hub', N'ngo.bao.chau@devspot.demo', N'PostgreSQL'),
    (N'HydroGrow Smart Farm', N'ly.gia.huy@devspot.demo', N'ESP32'),
    (N'HydroGrow Smart Farm', N'ly.gia.huy@devspot.demo', N'IoT'),
    (N'HydroGrow Smart Farm', N'ly.gia.huy@devspot.demo', N'MQTT')
) AS seed(ProjectTitle, CreatorEmail, SkillName)
JOIN dbo.Users owner ON owner.Email = seed.CreatorEmail
JOIN dbo.Projects p ON p.CreatorId = owner.UserId AND p.Title = seed.ProjectTitle
JOIN dbo.Skills s ON s.SkillName = seed.SkillName
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ProjectSkills ps WHERE ps.ProjectId = p.ProjectId AND ps.SkillId = s.SkillId
);

INSERT INTO dbo.ProjectLikes (ProjectId, UserId)
SELECT p.ProjectId, u.UserId
FROM (VALUES
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'tuan.kiet@devspot.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'huong.nguyen@fptsoft.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'mai.lan@devspot.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'anh.nguyen@devspot.demo'),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'nguyen.quang.huy@devspot.demo'),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'quoc.le@devspot.demo'),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'thao.vo@bap.demo'),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'hoang.duc.nam@devspot.demo'),
    (N'FloodAlert Han River', N'tuan.kiet@devspot.demo', N'linh.do@viettel.demo'),
    (N'FloodAlert Han River', N'tuan.kiet@devspot.demo', N'ly.gia.huy@devspot.demo'),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'quoc.le@devspot.demo'),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'huong.nguyen@fptsoft.demo'),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'do.minh.quan@devspot.demo'),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'duy.pham@mgm.demo'),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'vo.thanh.dat@devspot.demo'),
    (N'SQL Query Visualizer API', N'anh.nguyen@devspot.demo', N'duy.pham@mgm.demo'),
    (N'AI Mentor Mini', N'pham.minh.an@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'AI Mentor Mini', N'pham.minh.an@devspot.demo', N'thao.vo@bap.demo'),
    (N'VietCV ATS Scorer', N'pham.minh.an@devspot.demo', N'huong.nguyen@fptsoft.demo'),
    (N'EcoWaste Sensor System', N'hoang.duc.nam@devspot.demo', N'linh.do@viettel.demo'),
    (N'Student Career Matching AI', N'vu.phuong.thao@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'Augmented Campus Tour (AR)', N'dang.quoc.bao@devspot.demo', N'huong.nguyen@fptsoft.demo'),
    (N'Automated Lab Booking System', N'bui.khanh.linh@devspot.demo', N'linh.do@viettel.demo'),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'quoc.le@devspot.demo'),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'vu.phuong.thao@devspot.demo'),
    (N'MiniKube Deploy Dashboard', N'vo.thanh.dat@devspot.demo', N'duy.pham@mgm.demo'),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'thao.vo@bap.demo'),
    (N'FlashNote Offline KMP', N'do.minh.quan@devspot.demo', N'mai.lan@devspot.demo'),
    (N'API Guard Scanner', N'phan.hoai.nam@devspot.demo', N'linh.do@viettel.demo'),
    (N'Danang Tourism Pulse BI', N'truong.my.duyen@devspot.demo', N'thao.vo@bap.demo'),
    (N'Hoi An Lantern Quest 3D', N'huynh.tan.phat@devspot.demo', N'dang.quoc.bao@devspot.demo'),
    (N'TeamSync Capstone Hub', N'ngo.bao.chau@devspot.demo', N'duy.pham@mgm.demo'),
    (N'HydroGrow Smart Farm', N'ly.gia.huy@devspot.demo', N'tuan.kiet@devspot.demo')
) AS seed(ProjectTitle, CreatorEmail, Email)
JOIN dbo.Users owner ON owner.Email = seed.CreatorEmail
JOIN dbo.Projects p ON p.CreatorId = owner.UserId AND p.Title = seed.ProjectTitle
JOIN dbo.Users u ON u.Email = seed.Email
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ProjectLikes pl WHERE pl.ProjectId = p.ProjectId AND pl.UserId = u.UserId
);

INSERT INTO dbo.ProjectBookmarks (ProjectId, UserId)
SELECT p.ProjectId, u.UserId
FROM (VALUES
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'quoc.le@devspot.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'huong.nguyen@fptsoft.demo'),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'duy.pham@mgm.demo'),
    (N'AI Mentor Mini', N'pham.minh.an@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'minh.tran@nexusai.demo'),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'thao.vo@bap.demo'),
    (N'MiniKube Deploy Dashboard', N'vo.thanh.dat@devspot.demo', N'duy.pham@mgm.demo'),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'quoc.le@devspot.demo'),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'khoa.le@enouvo.demo'),
    (N'TeamSync Capstone Hub', N'ngo.bao.chau@devspot.demo', N'huong.nguyen@fptsoft.demo'),
    (N'API Guard Scanner', N'phan.hoai.nam@devspot.demo', N'linh.do@viettel.demo')
) AS seed(ProjectTitle, CreatorEmail, Email)
JOIN dbo.Users owner ON owner.Email = seed.CreatorEmail
JOIN dbo.Projects p ON p.CreatorId = owner.UserId AND p.Title = seed.ProjectTitle
JOIN dbo.Users u ON u.Email = seed.Email
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ProjectBookmarks b WHERE b.ProjectId = p.ProjectId AND b.UserId = u.UserId
);

INSERT INTO dbo.Follows (FollowerId, FolloweeId)
SELECT follower.UserId, followee.UserId
FROM (VALUES
    (N'minh.tran@nexusai.demo', N'tuan.kiet@devspot.demo'),
    (N'minh.tran@nexusai.demo', N'quoc.le@devspot.demo'),
    (N'minh.tran@nexusai.demo', N'pham.minh.an@devspot.demo'),
    (N'minh.tran@nexusai.demo', N'tran.ngoc.tram@devspot.demo'),
    (N'huong.nguyen@fptsoft.demo', N'quoc.le@devspot.demo'),
    (N'huong.nguyen@fptsoft.demo', N'mai.lan@devspot.demo'),
    (N'huong.nguyen@fptsoft.demo', N'dang.quoc.bao@devspot.demo'),
    (N'huong.nguyen@fptsoft.demo', N'ngo.bao.chau@devspot.demo'),
    (N'khoa.le@enouvo.demo', N'nguyen.quang.huy@devspot.demo'),
    (N'khoa.le@enouvo.demo', N'le.thu.ha@devspot.demo'),
    (N'khoa.le@enouvo.demo', N'vu.phuong.thao@devspot.demo'),
    (N'thao.vo@bap.demo', N'pham.minh.an@devspot.demo'),
    (N'thao.vo@bap.demo', N'tran.ngoc.tram@devspot.demo'),
    (N'thao.vo@bap.demo', N'truong.my.duyen@devspot.demo'),
    (N'duy.pham@mgm.demo', N'anh.nguyen@devspot.demo'),
    (N'duy.pham@mgm.demo', N'vo.thanh.dat@devspot.demo'),
    (N'linh.do@viettel.demo', N'phan.hoai.nam@devspot.demo'),
    (N'linh.do@viettel.demo', N'tuan.kiet@devspot.demo'),
    (N'quoc.le@devspot.demo', N'mai.lan@devspot.demo'),
    (N'quoc.le@devspot.demo', N'tuan.kiet@devspot.demo'),
    (N'quoc.le@devspot.demo', N'anh.nguyen@devspot.demo'),
    (N'quoc.le@devspot.demo', N'nguyen.quang.huy@devspot.demo'),
    (N'tuan.kiet@devspot.demo', N'quoc.le@devspot.demo'),
    (N'tuan.kiet@devspot.demo', N'hoang.duc.nam@devspot.demo'),
    (N'tuan.kiet@devspot.demo', N'ly.gia.huy@devspot.demo'),
    (N'mai.lan@devspot.demo', N'quoc.le@devspot.demo'),
    (N'mai.lan@devspot.demo', N'do.minh.quan@devspot.demo'),
    (N'anh.nguyen@devspot.demo', N'vo.thanh.dat@devspot.demo')
) AS seed(FollowerEmail, FolloweeEmail)
JOIN dbo.Users follower ON follower.Email = seed.FollowerEmail
JOIN dbo.Users followee ON followee.Email = seed.FolloweeEmail
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.Follows f WHERE f.FollowerId = follower.UserId AND f.FolloweeId = followee.UserId
);

INSERT INTO dbo.ProjectComments (ProjectId, UserId, Content, CreatedAt)
SELECT p.ProjectId, u.UserId, seed.Content, DATEADD(HOUR, -seed.HoursAgo, SYSUTCDATETIME())
FROM (VALUES
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'minh.tran@nexusai.demo',
     N'Ý tưởng kết nối dự án với bản đồ rất hữu ích cho việc tìm kiếm ứng viên địa phương.', 48),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'huong.nguyen@fptsoft.demo',
     N'Giao diện bản đồ quanh khu vực các trường đại học Đà Nẵng trực quan, rất hợp với đội Campus Hiring bên mình.', 20),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'mai.lan@devspot.demo',
     N'Phần cụm pin theo vị trí chạy mượt quá Quốc ơi, mình có thể đóng góp thêm bộ lọc theo kỹ năng nhé!', 10),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'nguyen.quang.huy@devspot.demo',
     N'App này quá cần cho sinh viên đi tuyến R16 xuống VKU mỗi sáng!', 15),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'quoc.le@devspot.demo',
     N'Phần xử lý trên thiết bị biên rất thú vị. Bạn có thể chia sẻ thêm về bộ dữ liệu không?', 42),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'thao.vo@bap.demo',
     N'Độ trễ suy luận trên thiết bị biên đạt dưới 50ms là rất ấn tượng đối với đồ án sinh viên.', 18),
    (N'FloodAlert Han River', N'tuan.kiet@devspot.demo', N'linh.do@viettel.demo',
     N'Dự án giải quyết bài toán thực tế mùa mưa miền Trung. Bên Viettel có chương trình hỗ trợ dự án Smart City đó em.', 24),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'tuan.kiet@devspot.demo',
     N'Giao diện theo dõi cảm biến thời gian thực rất trực quan.', 36),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'do.minh.quan@devspot.demo',
     N'Animation bằng Jetpack Compose mượt lắm, mình thích phần widget đếm ngược ngày thi.', 12),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'duy.pham@mgm.demo',
     N'Cách đánh index không gian và tách truy vấn bán kính khá gọn, bạn có benchmark với 100k bản ghi chưa?', 26),
    (N'SQL Query Visualizer API', N'anh.nguyen@devspot.demo', N'vo.thanh.dat@devspot.demo',
     N'Tool này cứu cánh cho mấy bạn học môn Hệ quản trị CSDL luôn!', 30),
    (N'AI Mentor Mini', N'pham.minh.an@devspot.demo', N'minh.tran@nexusai.demo',
     N'Lộ trình gợi ý theo từng mức độ kỹ năng khá hợp lý, có thể mở rộng thêm phần đánh giá dự án GitHub.', 22),
    (N'VietCV ATS Scorer', N'pham.minh.an@devspot.demo', N'huong.nguyen@fptsoft.demo',
     N'Sinh viên năm 3-4 rất cần công cụ kiểm tra CV kiểu này trước khi nộp thực tập.', 14),
    (N'EcoWaste Sensor System', N'hoang.duc.nam@devspot.demo', N'ly.gia.huy@devspot.demo',
     N'Pin nút LoRaWAN chạy thực tế được khoảng mấy tháng vậy bạn?', 32),
    (N'Student Career Matching AI', N'vu.phuong.thao@devspot.demo', N'khoa.le@enouvo.demo',
     N'Giao diện lọc kỹ năng mượt mà, phần giải thích độ phù hợp rất dễ hiểu.', 19),
    (N'Augmented Campus Tour (AR)', N'dang.quoc.bao@devspot.demo', N'huynh.tan.phat@devspot.demo',
     N'Tracking ARCore ngoài trời nắng ở Đà Nẵng xử lý ánh sáng tốt quá!', 28),
    (N'Automated Lab Booking System', N'bui.khanh.linh@devspot.demo', N'linh.do@viettel.demo',
     N'Quy trình check-in QR kết hợp phân quyền giảng viên rất chặt chẽ.', 21),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'le.thu.ha@devspot.demo',
     N'Màu sắc và thẻ địa điểm đẹp lắm, thêm bộ lọc quán mở khuya nữa là hoàn hảo!', 5),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'khoa.le@enouvo.demo',
     N'Bộ component chuẩn chỉnh, đội thiết kế bên Enouvo rất thích phong cách tối giản này.', 9),
    (N'MiniKube Deploy Dashboard', N'vo.thanh.dat@devspot.demo', N'duy.pham@mgm.demo',
     N'Kiến trúc backend Go nhẹ và phản hồi log realtime ổn định.', 11),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'minh.tran@nexusai.demo',
     N'Độ chính xác nhận diện xe máy vào ban đêm khá tốt, bên mình muốn xem thêm demo thực tế.', 7),
    (N'TeamSync Capstone Hub', N'ngo.bao.chau@devspot.demo', N'quoc.le@devspot.demo',
     N'Tính năng tự động tổng hợp commit GitHub theo tuần rất hữu ích cho nhóm làm đồ án.', 16)
) AS seed(ProjectTitle, CreatorEmail, Email, Content, HoursAgo)
JOIN dbo.Users owner ON owner.Email = seed.CreatorEmail
JOIN dbo.Projects p ON p.CreatorId = owner.UserId AND p.Title = seed.ProjectTitle
JOIN dbo.Users u ON u.Email = seed.Email
WHERE NOT EXISTS (
    SELECT 1
    FROM dbo.ProjectComments c
    WHERE c.ProjectId = p.ProjectId AND c.UserId = u.UserId AND c.Content = seed.Content
);

INSERT INTO dbo.Messages (SenderId, ReceiverId, Content, IsRead, SentAt)
SELECT sender.UserId, receiver.UserId, seed.Content, seed.IsRead, DATEADD(MINUTE, -seed.MinutesAgo, SYSUTCDATETIME())
FROM (VALUES
    (N'minh.tran@nexusai.demo', N'tuan.kiet@devspot.demo',
     N'Chào Kiệt, bên mình muốn trao đổi thêm về dự án Cybersafe IoT.', 1, 1440),
    (N'tuan.kiet@devspot.demo', N'minh.tran@nexusai.demo',
     N'Cảm ơn anh, em sẵn sàng trao đổi thêm về dự án.', 1, 1410),
    (N'minh.tran@nexusai.demo', N'tuan.kiet@devspot.demo',
     N'Anh đã gửi lời mời phỏng vấn vị trí Thực tập sinh Edge AI, em kiểm tra mục Lịch phỏng vấn nhé!', 0, 120),
    (N'huong.nguyen@fptsoft.demo', N'quoc.le@devspot.demo',
     N'Chào Quốc, chị xem qua DevSpot Location-Based Hub và Danang Bus Tracker của em rất ấn tượng.', 1, 900),
    (N'quoc.le@devspot.demo', N'huong.nguyen@fptsoft.demo',
     N'Dạ em cảm ơn chị Hương ạ! Em đang tìm cơ hội thực tập Android/Full-stack tại Đà Nẵng kỳ tới.', 1, 860),
    (N'huong.nguyen@fptsoft.demo', N'quoc.le@devspot.demo',
     N'Tuyệt quá, bên FPT Software Đà Nẵng đang mở đợt Fresher/Intern Kotlin. Em rảnh chiều thứ 5 để phỏng vấn online không?', 0, 45),
    (N'khoa.le@enouvo.demo', N'quoc.le@devspot.demo',
     N'Hi Quốc, bên Enouvo có vị trí Mobile Intern làm sản phẩm bản đồ du lịch, em có quan tâm không?', 0, 25),
    (N'khoa.le@enouvo.demo', N'mai.lan@devspot.demo',
     N'Chào Lan, dự án UniSchedule Compose của em có UI rất chỉn chu. Bên anh muốn mời em trao đổi thêm.', 1, 600),
    (N'mai.lan@devspot.demo', N'khoa.le@enouvo.demo',
     N'Dạ em rất hứng thú ạ, anh cho em xin thêm thông tin về thời gian trao đổi nhé!', 1, 550),
    (N'duy.pham@mgm.demo', N'anh.nguyen@devspot.demo',
     N'Chào Hoàng Anh, anh ấn tượng với API Geo Radar và SQL Query Visualizer của em.', 1, 720),
    (N'anh.nguyen@devspot.demo', N'duy.pham@mgm.demo',
     N'Em cảm ơn anh Duy! Em rất mong có cơ hội tìm hiểu thêm về đội Backend tại MGM.', 1, 680),
    (N'duy.pham@mgm.demo', N'anh.nguyen@devspot.demo',
     N'Anh đã gửi lịch trao đổi kỹ thuật 45 phút vào tuần sau, em xác nhận giúp anh nha.', 0, 90),
    (N'minh.tran@nexusai.demo', N'tran.ngoc.tram@devspot.demo',
     N'Chào Trâm, bên Nexus AI Labs đang triển khai bài toán Computer Vision giao thông, em gửi thêm demo TrafficFlow nhé.', 0, 180),
    (N'thao.vo@bap.demo', N'pham.minh.an@devspot.demo',
     N'Chào An, bên BAP Software thấy dự án VietCV ATS Scorer của em rất hợp với team AI Lab.', 1, 500),
    (N'pham.minh.an@devspot.demo', N'thao.vo@bap.demo',
     N'Dạ em cảm ơn chị Thảo, em có thể gửi link demo trực tiếp và báo cáo kỹ thuật cho team xem trước ạ.', 0, 460),
    (N'linh.do@viettel.demo', N'bui.khanh.linh@devspot.demo',
     N'Chào Khánh Linh, Viettel Software Đà Nẵng đang tuyển thực tập sinh Flutter & Cloud, em quan tâm không?', 0, 210),
    (N'quoc.le@devspot.demo', N'mai.lan@devspot.demo',
     N'Lan ơi, cuối tuần này nhóm mình họp test API bản đồ trên máy thật nhé!', 1, 300),
    (N'mai.lan@devspot.demo', N'quoc.le@devspot.demo',
     N'Ok Quốc, sáng thứ 7 ở thư viện UTE nha!', 1, 285)
) AS seed(SenderEmail, ReceiverEmail, Content, IsRead, MinutesAgo)
JOIN dbo.Users sender ON sender.Email = seed.SenderEmail
JOIN dbo.Users receiver ON receiver.Email = seed.ReceiverEmail
WHERE NOT EXISTS (
    SELECT 1
    FROM dbo.Messages m
    WHERE m.SenderId = sender.UserId AND m.ReceiverId = receiver.UserId AND m.Content = seed.Content
);

INSERT INTO dbo.InterviewInvitations
    (RecruiterId, CreatorId, ProjectId, ScheduledAt, Location, SalaryOffer, Note, Status)
SELECT recruiter.UserId, creator.UserId, p.ProjectId,
       seed.ScheduledAt, seed.Location, seed.SalaryOffer, seed.Note, seed.Status
FROM (VALUES
    (N'minh.tran@nexusai.demo', N'tuan.kiet@devspot.demo', N'Cybersafe IoT / Edge AI',
     '2027-01-15T09:30:00', N'Văn phòng Nexus AI Labs, Đà Nẵng',
     N'15.000.000 - 20.000.000 VNĐ/tháng',
     N'Bên mình ấn tượng với dự án Cybersafe IoT và muốn trao đổi về cơ hội cộng tác.', 'Pending'),
    (N'huong.nguyen@fptsoft.demo', N'quoc.le@devspot.demo', N'DevSpot Location-Based Hub',
     '2027-01-18T14:00:00', N'FPT Complex, Ngũ Hành Sơn, Đà Nẵng (hoặc Online Teams)',
     N'8.000.000 - 12.000.000 VNĐ/tháng (Intern/Fresher)',
     N'Mời em trao đổi kỹ thuật vị trí Android/Full-stack Developer sau khi xem dự án DevSpot.', 'Pending'),
    (N'khoa.le@enouvo.demo', N'quoc.le@devspot.demo', N'Danang Bus Live Tracker',
     '2027-01-20T10:00:00', N'Enouvo Space, 15 Tạ Mỹ Duật, Sơn Trà, Đà Nẵng',
     N'7.000.000 - 10.000.000 VNĐ/tháng',
     N'Trao đổi về kinh nghiệm xử lý bản đồ thời gian thực và cơ hội thực tập Mobile.', 'Accepted'),
    (N'minh.tran@nexusai.demo', N'quoc.le@devspot.demo', N'DevSpot Location-Based Hub',
     '2027-01-22T15:30:00', N'Google Meet (Link gửi qua chat)',
     N'10.000.000 - 14.000.000 VNĐ/tháng',
     N'Mời Quốc giới thiệu kiến trúc backend ASP.NET Core và SQL Server của dự án.', 'Proposed'),
    (N'khoa.le@enouvo.demo', N'mai.lan@devspot.demo', N'UniSchedule Compose',
     '2027-01-19T09:00:00', N'15 Tạ Mỹ Duật, Sơn Trà, Đà Nẵng',
     N'7.500.000 - 11.000.000 VNĐ/tháng',
     N'Rất thích giao diện Jetpack Compose của em, hẹn em buổi phỏng vấn trực tiếp.', 'Pending'),
    (N'duy.pham@mgm.demo', N'anh.nguyen@devspot.demo', N'DevSpot Geo Radar',
     '2027-01-21T14:30:00', N'7 Phan Châu Trinh, Hải Châu, Đà Nẵng',
     N'12.000.000 - 16.000.000 VNĐ/tháng',
     N'Phỏng vấn kỹ thuật Backend & tối ưu truy vấn SQL cho vị trí Junior Backend.', 'Pending'),
    (N'minh.tran@nexusai.demo', N'tran.ngoc.tram@devspot.demo', N'TrafficFlow Vision DN',
     '2027-01-23T10:00:00', N'Văn phòng Nexus AI Labs, Khu Công Nghệ Cao',
     N'10.000.000 - 15.000.000 VNĐ/tháng',
     N'Trao đổi bài toán Computer Vision cho dự án giao thông thông minh.', 'Pending'),
    (N'thao.vo@bap.demo', N'pham.minh.an@devspot.demo', N'VietCV ATS Scorer',
     '2027-01-24T15:00:00', N'81 Quang Trung, Hải Châu, Đà Nẵng',
     N'9.000.000 - 13.000.000 VNĐ/tháng',
     N'Mời An tham gia phỏng vấn thực tập sinh AI/NLP tại BAP Software.', 'Accepted'),
    (N'duy.pham@mgm.demo', N'vo.thanh.dat@devspot.demo', N'MiniKube Deploy Dashboard',
     '2027-01-25T09:30:00', N'7 Phan Châu Trinh, Hải Châu, Đà Nẵng',
     N'11.000.000 - 15.000.000 VNĐ/tháng',
     N'Đánh giá năng lực DevOps/Go cho đội nền tảng cloud.', 'Pending'),
    (N'linh.do@viettel.demo', N'bui.khanh.linh@devspot.demo', N'Automated Lab Booking System',
     '2027-01-26T14:00:00', N'Tòa nhà Viettel Đà Nẵng, Đường 2/9',
     N'8.000.000 - 11.000.000 VNĐ/tháng',
     N'Phỏng vấn vị trí Thực tập sinh Mobile Flutter & Cloud.', 'Declined')
) AS seed(RecruiterEmail, CreatorEmail, ProjectTitle, ScheduledAt, Location, SalaryOffer, Note, Status)
JOIN dbo.Users recruiter ON recruiter.Email = seed.RecruiterEmail
JOIN dbo.Users creator ON creator.Email = seed.CreatorEmail
JOIN dbo.RecruiterProfiles rp ON rp.UserId = recruiter.UserId
JOIN dbo.Projects p ON p.CreatorId = creator.UserId AND p.Title = seed.ProjectTitle
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.InterviewInvitations i
    WHERE i.RecruiterId = recruiter.UserId AND i.CreatorId = creator.UserId AND i.ProjectId = p.ProjectId
);

INSERT INTO dbo.ProjectReviews (ProjectId, ReviewerId, Rating, Content, CreatedAt)
SELECT p.ProjectId, u.UserId, seed.Rating, seed.Content, DATEADD(HOUR, -seed.HoursAgo, SYSUTCDATETIME())
FROM (VALUES
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'minh.tran@nexusai.demo', 5,
     N'Dự án có ý tưởng thực tế, trình bày rõ ràng và có tiềm năng ứng dụng.', 48),
    (N'Cybersafe IoT / Edge AI', N'tuan.kiet@devspot.demo', N'thao.vo@bap.demo', 5,
     N'Kiến trúc Edge AI tối ưu tài nguyên tốt, mã nguồn tổ chức sạch sẽ.', 24),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'minh.tran@nexusai.demo', 5,
     N'Sản phẩm hoàn chỉnh từ Android đến ASP.NET Core API và SQL Server, rất ấn tượng!', 36),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'huong.nguyen@fptsoft.demo', 5,
     N'Trải nghiệm bản đồ và luồng tuyển dụng trực quan, phù hợp hệ sinh thái sinh viên Đà Nẵng.', 18),
    (N'DevSpot Location-Based Hub', N'quoc.le@devspot.demo', N'tuan.kiet@devspot.demo', 4,
     N'Tính năng mượt, nếu thêm bộ lọc theo trường đại học nữa sẽ cực kỳ tiện.', 12),
    (N'Danang Bus Live Tracker', N'quoc.le@devspot.demo', N'khoa.le@enouvo.demo', 5,
     N'Ứng dụng hữu ích, xử lý vị trí trên OSMDroid ổn định.', 20),
    (N'Smart Campus Monitor', N'mai.lan@devspot.demo', N'huong.nguyen@fptsoft.demo', 5,
     N'Hiển thị dữ liệu MQTT rõ ràng, giao diện sạch và dễ đọc trên màn hình nhỏ.', 30),
    (N'UniSchedule Compose', N'mai.lan@devspot.demo', N'khoa.le@enouvo.demo', 5,
     N'UI Jetpack Compose hiện đại, trải nghiệm người dùng rất mượt.', 16),
    (N'DevSpot Geo Radar', N'anh.nguyen@devspot.demo', N'duy.pham@mgm.demo', 5,
     N'Thiết kế API chuẩn REST, truy vấn tọa độ nhanh và dễ bảo trì.', 28),
    (N'SQL Query Visualizer API', N'anh.nguyen@devspot.demo', N'minh.tran@nexusai.demo', 4,
     N'Ý tưởng tốt, giúp hình dung bottleneck của câu truy vấn nhanh chóng.', 40),
    (N'AI Mentor Mini', N'pham.minh.an@devspot.demo', N'minh.tran@nexusai.demo', 5,
     N'Đề xuất lộ trình học sát thực tế, có tính cá nhân hóa cao.', 22),
    (N'VietCV ATS Scorer', N'pham.minh.an@devspot.demo', N'thao.vo@bap.demo', 5,
     N'Công cụ thiết thực cho sinh viên IT, độ chính xác trích xuất kỹ năng tốt.', 14),
    (N'EcoWaste Sensor System', N'hoang.duc.nam@devspot.demo', N'linh.do@viettel.demo', 4,
     N'Phần cứng chắc chắn, kết nối LoRaWAN ổn định trong phạm vi khuôn viên.', 34),
    (N'Student Career Matching AI', N'vu.phuong.thao@devspot.demo', N'khoa.le@enouvo.demo', 5,
     N'Giao diện web đẹp, luồng gợi ý việc làm rõ ràng.', 19),
    (N'Augmented Campus Tour (AR)', N'dang.quoc.bao@devspot.demo', N'huong.nguyen@fptsoft.demo', 5,
     N'Trải nghiệm AR sinh động, rất phù hợp cho ngày hội tuyển sinh.', 25),
    (N'Automated Lab Booking System', N'bui.khanh.linh@devspot.demo', N'linh.do@viettel.demo', 4,
     N'Hệ thống quản lý lịch phòng lab gọn gàng, dễ triển khai thực tế.', 27),
    (N'Danang Local Eats Map', N'nguyen.quang.huy@devspot.demo', N'khoa.le@enouvo.demo', 5,
     N'App Flutter chạy mượt, dữ liệu quán ăn quanh các trường ĐH rất gần gũi.', 8),
    (N'DesignKit VN Components', N'le.thu.ha@devspot.demo', N'khoa.le@enouvo.demo', 5,
     N'Design system chỉn chu, tài liệu hướng dẫn sử dụng rất rõ ràng.', 11),
    (N'MiniKube Deploy Dashboard', N'vo.thanh.dat@devspot.demo', N'duy.pham@mgm.demo', 5,
     N'Giải quyết đúng nỗi đau deploy đồ án của sinh viên, code Go rất gọn.', 15),
    (N'TrafficFlow Vision DN', N'tran.ngoc.tram@devspot.demo', N'minh.tran@nexusai.demo', 5,
     N'Mô hình nhận diện ổn định, trình bày metric đánh giá đầy đủ.', 9),
    (N'TeamSync Capstone Hub', N'ngo.bao.chau@devspot.demo', N'duy.pham@mgm.demo', 4,
     N'Tích hợp GitHub hữu ích, kiến trúc Next.js + Spring Boot bài bản.', 21)
) AS seed(ProjectTitle, CreatorEmail, ReviewerEmail, Rating, Content, HoursAgo)
JOIN dbo.Users owner ON owner.Email = seed.CreatorEmail
JOIN dbo.Projects p ON p.CreatorId = owner.UserId AND p.Title = seed.ProjectTitle
JOIN dbo.Users u ON u.Email = seed.ReviewerEmail
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ProjectReviews r WHERE r.ProjectId = p.ProjectId AND r.ReviewerId = u.UserId
);

INSERT INTO dbo.Notifications (UserId, Title, Body, Type, ReferenceId, IsRead)
SELECT creator.UserId, seed.Title, seed.Body, seed.Type, p.ProjectId, seed.IsRead
FROM (VALUES
    (N'tuan.kiet@devspot.demo', N'Cybersafe IoT / Edge AI', N'Lời mời phỏng vấn',
     N'Nexus AI Labs muốn trao đổi về dự án Cybersafe IoT / Edge AI.', 'Interview', 0),
    (N'quoc.le@devspot.demo', N'DevSpot Location-Based Hub', N'Lời mời phỏng vấn mới',
     N'FPT Software Đà Nẵng đã gửi lời mời phỏng vấn cho dự án DevSpot Location-Based Hub.', 'Interview', 0),
    (N'quoc.le@devspot.demo', N'Danang Bus Live Tracker', N'Lịch phỏng vấn đã xác nhận',
     N'Enouvo IT Solutions đã xác nhận lịch trao đổi về Danang Bus Live Tracker.', 'Interview', 1),
    (N'quoc.le@devspot.demo', N'DevSpot Location-Based Hub', N'Dự án nhận đánh giá 5 sao',
     N'Trần Minh (Nexus AI Labs) vừa đánh giá 5 sao cho DevSpot Location-Based Hub.', 'Review', 0),
    (N'mai.lan@devspot.demo', N'UniSchedule Compose', N'Lời mời phỏng vấn',
     N'Enouvo IT Solutions muốn mời bạn phỏng vấn vị trí Android Intern.', 'Interview', 0),
    (N'anh.nguyen@devspot.demo', N'DevSpot Geo Radar', N'Lời mời phỏng vấn',
     N'MGM Technology Partners Vietnam đã gửi lời mời trao đổi kỹ thuật Backend.', 'Interview', 0),
    (N'pham.minh.an@devspot.demo', N'VietCV ATS Scorer', N'Dự án được lưu lại',
     N'BAP Software Đà Nẵng đã quan tâm và gửi lời mời trao đổi về VietCV ATS Scorer.', 'Interview', 1),
    (N'tran.ngoc.tram@devspot.demo', N'TrafficFlow Vision DN', N'Lời mời phỏng vấn',
     N'Nexus AI Labs muốn trao đổi về mô hình Computer Vision giao thông.', 'Interview', 0),
    (N'vo.thanh.dat@devspot.demo', N'MiniKube Deploy Dashboard', N'Lời mời phỏng vấn',
     N'MGM Technology Partners Vietnam muốn trao đổi về dự án MiniKube Deploy Dashboard.', 'Interview', 0)
) AS seed(Email, ProjectTitle, Title, Body, Type, IsRead)
JOIN dbo.Users creator ON creator.Email = seed.Email
JOIN dbo.Projects p ON p.CreatorId = creator.UserId AND p.Title = seed.ProjectTitle
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.Notifications n
    WHERE n.UserId = creator.UserId AND n.Title = seed.Title AND n.Body = seed.Body
);

COMMIT TRANSACTION;
GO
