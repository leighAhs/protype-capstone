-- Remove only the sample Admin/admin account from either supplied database export.
DELETE FROM `users`
WHERE `username` = 'Admin'
  AND `role` = 'ADMIN'
  AND `password` IN (
    'admin',
    'pbkdf2$210000$vX8pYuCgsXuFxVvjNtF+rA==$ecVEnlL+F/LZRr1h7APct5qIJOLBm7h9TKMc1ysxf9M='
  );
