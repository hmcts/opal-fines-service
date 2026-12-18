CREATE OR REPLACE PROCEDURE p_adj_def_transactions_control_totals(
IN pi_defendant_transaction_id  defendant_transactions.defendant_transaction_id%TYPE,
IN pi_business_unit_id          business_units.business_unit_id%TYPE
)
LANGUAGE 'plpgsql'
AS 
$procedure$
/** 

 * OPAL Program 

 * 

 * MODULE      : p_adj_def_transactions_control_totals

 * 

 * DESCRIPTION : p_adj_def_transactions_control_totals stored procedure is for
 *               Adjusting Control Total for Allocate Payment to Defendant Account Function.

 * 

 * PARAMETERS  : pi_defendant_transaction_id      -the defendant transaction which is being adjusted. Will be used to find the related result_id.
 *               pi_business_unit_id              – the related business unit id for this defendant account.
 
 * VERSION HISTORY: 
 * 
 * Date        Author       Version  Nature of Change 
 * 30/11/2026  S Akinkugbe   1.0     1.0  PO-11496 Initial implementation - Create the p_adj_def_transactions_control_totals
 *                                 
 **/ 
DECLARE
r_alloc_rel                   record;
v_context_array               VARCHAR[]:= ARRAY['AMOUNT_RECEIVED','CASH_RECEIPTS'];
v_item_amounts                control_total_item_amount_type[];
v_context_txt                 VARCHAR;
v_imposition_cat              VARCHAR;
v_item_number                 control_total_item_amount_type.item_number%TYPE;
v_amount                      allocations.allocated_amount%TYPE;
v_allocation_id               allocations.allocation_id%TYPE;
c_associated_record_type      CONSTANT t_associated_record_type_enum:='allocations';
c_control_total_type          CONSTANT control_total_item_amount_type.control_total_type%TYPE:='CT';
v_pg_exception_detail         TEXT;
BEGIN

     IF pi_defendant_transaction_id IS NULL THEN
       RAISE EXCEPTION 'Defendant Transaction ID cannot be null' 
        USING ERRCODE= 'P5006',
         DETAIL='p_adj_def_transactions_control_totals: pi_defendant_transaction_id';
     END IF;
     
     IF pi_business_unit_id IS NULL THEN
       RAISE EXCEPTION 'Business Unit ID cannot be null' 
        USING ERRCODE= 'P5007',
         DETAIL='p_adj_def_transactions_control_totals: pi_business_unit_id';
     END IF;     

	FOR r_alloc_rel IN (SELECT a.allocation_id,
						       a.imposition_id,
						       a.allocated_amount,
						       i.result_id,
						       r.imposition_category 
						 FROM defendant_accounts da
							JOIN defendant_transactions dt ON dt.defendant_account_id=da.defendant_account_id
							JOIN allocations a ON a.defendant_transaction_id=dt.defendant_transaction_id
							JOIN impositions i ON i.imposition_id=a.imposition_id
							JOIN results r ON i.result_id=r.result_id
						 WHERE dt.defendant_transaction_id=pi_defendant_transaction_id)  LOOP
			
			 v_allocation_id:= r_alloc_rel.allocation_id; 		
		     v_imposition_cat:=r_alloc_rel.imposition_category;
		     v_amount:= r_alloc_rel.allocated_amount; 
		     v_item_amounts:= NULL::control_total_item_amount_type;
		     
		     IF v_imposition_cat IS NULL THEN
		       RAISE EXCEPTION 'Imposition category cannot be null'
		       USING ERRCODE='P5008',
		       DETAIL='p_adj_def_transactions_control_totals: imposition_category';
		     END IF; 
	     
			FOREACH v_context_txt IN ARRAY v_context_array
			LOOP
		  
			   v_item_number:= f_get_item_num_for_imp_cat(pi_imposition_category:=v_imposition_cat::t_imposition_category_enum,
			                                                 pi_context:=v_context_txt::t_imp_cat_item_num_context_enum);
			
			   IF COALESCE(ARRAY_LENGTH(v_item_amounts,1),0) =0  THEN			   
			   
			        v_item_amounts[1]:=ROW(c_control_total_type,v_item_number,v_amount)::control_total_item_amount_type;
			      
			   ELSE 
			     
			       v_item_amounts := v_item_amounts||ARRAY[(c_control_total_type,v_item_number,v_amount)::control_total_item_amount_type];
			   END IF;
		    END LOOP;
	        
	        CALL p_adjust_control_totals(pi_business_unit_id:= pi_business_unit_id,
	                                   pi_item_amounts := v_item_amounts,
	                                   pi_counter_item_number:= NULL,
	                                   pi_account_count:= NULL,
	                                   pi_associated_record_type:=c_associated_record_type,
	                                   pi_associated_record_id:=v_allocation_id::varchar);
	
  END LOOP;
 EXCEPTION
    WHEN SQLSTATE 'P5006'OR SQLSTATE 'P5007' OR SQLSTATE 'P5008' THEN 
        --When custom exception just re-raise it so it's not manipulated
        RAISE NOTICE 'Error in p_adj_def_transactions_control_totals: % - %', SQLSTATE, SQLERRM;
        RAISE;
    WHEN OTHERS THEN
        --Log error and re-raise the exception ensuring the caller has access to the complete exception details.
        GET STACKED DIAGNOSTICS v_pg_exception_detail = PG_EXCEPTION_DETAIL;
        RAISE NOTICE 'Error in p_adj_def_transactions_control_totals: % - %', SQLSTATE, SQLERRM;
        RAISE NOTICE 'Error details: %', v_pg_exception_detail;
        RAISE EXCEPTION 'Error in p_adj_def_transactions_control_totals: % - %', SQLSTATE, SQLERRM 
            USING DETAIL = v_pg_exception_detail;
 END
 $procedure$;