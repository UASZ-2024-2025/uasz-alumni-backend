-- CV importé retiré par son auteur : il n'est plus proposé, mais les candidatures déjà envoyées gardent leur copie.
ALTER TABLE cv_files ADD COLUMN deleted_at TIMESTAMP WITH TIME ZONE;
